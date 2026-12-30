package com.bodymist.openbudgetbook.data.backup

import androidx.room.withTransaction
import com.bodymist.openbudgetbook.data.db.*
import com.bodymist.openbudgetbook.data.repository.MAX_TRANSACTION_AMOUNT
import com.bodymist.openbudgetbook.data.repository.remainingCapacity
import com.bodymist.openbudgetbook.data.seed.DatabaseSeeder
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToLong

class UnsupportedLegacyXlsException : IllegalArgumentException(
    "구형 엑셀(.xls) 파일입니다. 엑셀이나 구글 스프레드시트에서 .xlsx 또는 .csv/.tsv 형식으로 다시 저장한 뒤 가져와 주세요.",
)

internal class ImportSizeException : IllegalArgumentException(
    "파일이 너무 큽니다. 기간별로 나누어 저장한 뒤 다시 가져와 주세요.",
)

data class ImportedLedgerRecord(
    val dateEpochMillis: Long,
    val type: TransactionType,
    val amount: Long,
    val account: String,
    val toAccount: String?,
    val category: String?,
    val title: String,
    val memo: String,
    val installmentMonths: Int?,
) {
    internal val categoryPair: Pair<String, CategoryType>?
        get() = category?.let { it to CategoryType.valueOf(type.name) }
}

private fun String.key() = trim().lowercase()
private fun Pair<String, CategoryType>.key() = first.key() to second
private val categoryPrefix = Regex("""^[\p{S}\p{M}\p{Z}\s\u200D]+""")
private fun String.withoutSymbols() = replaceFirst(categoryPrefix, "").ifBlank { this }

private fun Pair<String, CategoryType>.lookupKey(categories: Map<Pair<String, CategoryType>, Long>): Pair<String, CategoryType> {
    val exact = key()
    if (exact in categories) return exact
    val plain = first.withoutSymbols().key() to second
    return if (plain in categories) plain else exact
}

class SpreadsheetImportPreview internal constructor(
    val sourceFormatLabel: String,
    val records: List<ImportedLedgerRecord>,
    /** Malformed rows only. The transfer-in rows are reported separately. */
    val skippedRowCount: Int,
    val skippedTransferInCount: Int,
    val newAccountNames: List<String>,
    val newCategoryPairs: List<Pair<String, CategoryType>>,
    duplicates: Set<Int>,
) {
    val totalParsedCount = records.size
    val incomeCount = records.count { it.type == TransactionType.INCOME }
    val expenseCount = records.count { it.type == TransactionType.EXPENSE }
    val transferCount = records.count { it.type == TransactionType.TRANSFER }
    val duplicateCount = duplicates.size

    // Compute both sets of counts off the main thread, before displaying the dialog.
    internal val withoutDuplicates: SpreadsheetImportPreview = if (duplicates.isEmpty()) this else {
        val selected = records.filterIndexed { index, _ -> index !in duplicates }
        val categories = selected.mapNotNullTo(mutableSetOf()) { it.categoryPair?.key() }
        // A duplicate always references existing accounts, but can have a new category.
        SpreadsheetImportPreview(sourceFormatLabel, selected, skippedRowCount, skippedTransferInCount,
            newAccountNames, newCategoryPairs.filter { it.key() in categories }, emptySet())
    }
}

data class SpreadsheetImportResult(val insertedCount: Int, val skippedDuplicateCount: Int)

class SpreadsheetImporter(private val database: BudgetDatabase) {
    suspend fun previewImport(inputStream: InputStream, fileName: String? = null): SpreadsheetImportPreview =
        withContext(Dispatchers.IO) {
            val table = TableParser(ZoneId.systemDefault())
            val format = table.read(inputStream, fileName)
            database.withTransaction {
                val accounts = accountIds()
                val categories = categoryIds()
                val newAccounts = linkedMapOf<String, String>()
                val newCategories = linkedMapOf<Pair<String, CategoryType>, Pair<String, CategoryType>>()
                for (row in table.records) {
                    for (name in listOfNotNull(row.account, row.toAccount)) {
                        if (name.key() !in accounts) newAccounts.putIfAbsent(name.key(), name)
                    }
                    row.categoryPair?.let {
                        if (it.lookupKey(categories) !in categories) newCategories.putIfAbsent(it.key(), it)
                    }
                }
                SpreadsheetImportPreview(format, table.records, table.skipped, table.transferIns,
                    newAccounts.values.toList(), newCategories.values.toList(), duplicates(table.records, accounts))
            }
        }

    suspend fun executeImport(
        preview: SpreadsheetImportPreview,
        skipDuplicates: Boolean = true,
    ): SpreadsheetImportResult = database.withTransaction {
        val accounts = accountIds()
        val categories = categoryIds()
        val groups = database.accountGroupDao().getAll().associateTo(mutableMapOf()) { it.type to it.id }
        // The book may have changed since the user opened the preview.
        val skipped = if (skipDuplicates) duplicates(preview.records, accounts) else emptySet()
        val opening = database.accountDao().openingMagnitude(0)
        var capacity = remainingCapacity(Long.MAX_VALUE - opening, database.transactionDao().totalAmount(0))
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val batch = ArrayList<TransactionEntity>(500)

        suspend fun accountId(name: String): Long = accounts.getOrPut(name.key()) {
            val type = inferGroup(name)
            val group = groups.getOrPut(type) {
                val label = DatabaseSeeder.DEFAULT_GROUPS.first { it.second == type }.first
                database.accountGroupDao().insert(AccountGroupEntity(name = label, type = type, sortOrder = groups.size))
            }
            database.accountDao().insert(AccountEntity(groupId = group, name = name,
                isCreditCard = type == AccountGroupType.CREDIT_CARD, sortOrder = accounts.size))
        }

        for ((index, row) in preview.records.withIndex()) {
            if (index in skipped) continue
            capacity = remainingCapacity(capacity, row.amount)
            val categoryId = row.categoryPair?.let { pair ->
                categories.getOrPut(pair.lookupKey(categories)) {
                    val (name, type) = pair
                    val defaults = if (type == CategoryType.INCOME) DatabaseSeeder.INCOME_CATEGORIES
                        else DatabaseSeeder.EXPENSE_CATEGORIES
                    val style = defaults.firstOrNull { it.name == name }
                        ?: defaults.firstOrNull { it.name == name.withoutSymbols() } ?: defaults.last()
                    database.categoryDao().insert(CategoryEntity(name = name, type = type,
                        iconKey = style.iconKey, colorHex = style.colorHex, sortOrder = categories.size))
                }
            }
            batch += TransactionEntity(
                type = row.type, amount = row.amount, dateEpochMillis = row.dateEpochMillis,
                yearMonth = DateFormatters.yearMonthOf(row.dateEpochMillis, zone), categoryId = categoryId,
                accountId = accountId(row.account), toAccountId = row.toAccount?.let { accountId(it) },
                title = row.title, memo = row.memo, installmentMonths = row.installmentMonths,
                source = TransactionSource.IMPORT, createdAt = now, updatedAt = now,
            )
            if (batch.size == 500) {
                database.transactionDao().insertAll(batch)
                batch.clear()
            }
        }
        if (batch.isNotEmpty()) database.transactionDao().insertAll(batch)
        SpreadsheetImportResult(preview.records.size - skipped.size, skipped.size)
    }

    private suspend fun accountIds() = database.accountDao().getAll()
        .associateTo(mutableMapOf()) { it.name.key() to it.id }

    private suspend fun categoryIds() = database.categoryDao().getAll()
        .associateTo(mutableMapOf()) { (it.name.key() to it.type) to it.id }

    private data class TransactionKey(
        val date: Long, val type: TransactionType, val amount: Long,
        val accountId: Long, val toAccountId: Long?, val title: String,
    )

    private fun duplicates(records: List<ImportedLedgerRecord>, accounts: Map<String, Long>): Set<Int> {
        if (records.isEmpty() || accounts.isEmpty()) return emptySet()
        val existing = mutableSetOf<TransactionKey>()
        val sql = """
            SELECT dateEpochMillis, type, amount, accountId, toAccountId, title
            FROM transactions WHERE dateEpochMillis BETWEEN ? AND ?
        """.trimIndent()
        val range = arrayOf(records.minOf { it.dateEpochMillis }, records.maxOf { it.dateEpochMillis })
        database.openHelper.readableDatabase.query(sql, range).use { cursor ->
            while (cursor.moveToNext()) {
                existing += TransactionKey(cursor.getLong(0), TransactionType.valueOf(cursor.getString(1)),
                    cursor.getLong(2), cursor.getLong(3), if (cursor.isNull(4)) null else cursor.getLong(4),
                    cursor.getString(5))
            }
        }
        return records.indices.filterTo(mutableSetOf()) { i ->
            val row = records[i]
            val from = accounts[row.account.key()] ?: return@filterTo false
            val to = row.toAccount?.let { accounts[it.key()] ?: return@filterTo false }
            TransactionKey(row.dateEpochMillis, row.type, row.amount, from, to, row.title) in existing
        }
    }

    private fun inferGroup(name: String) = when {
        "체크" in name -> AccountGroupType.DEBIT_CARD
        "대출" in name -> AccountGroupType.LOAN
        "신용" in name || "카드" in name -> AccountGroupType.CREDIT_CARD
        "현금" in name || "지갑" in name -> AccountGroupType.CASH
        listOf("적금", "예금", "저축", "투자", "주식").any { it in name } -> AccountGroupType.SAVINGS
        else -> AccountGroupType.BANK
    }
}

private class TableParser(private val zone: ZoneId) {
    val records = mutableListOf<ImportedLedgerRecord>()
    var skipped = 0
    var transferIns = 0
    private var columns: Columns? = null

    private fun readBytes(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val size = input.read(buffer)
            if (size == -1) break
            if (output.size() + size > 16 * 1024 * 1024) throw ImportSizeException()
            val checkSignature = output.size() < 4 && output.size() + size >= 4
            output.write(buffer, 0, size)
            if (checkSignature && output.toByteArray().startsWithBytes(0xD0, 0xCF, 0x11, 0xE0)) {
                throw UnsupportedLegacyXlsException()
            }
        }
        return output.toByteArray()
    }

    fun read(input: InputStream, fileName: String?): String {
        val bytes = readBytes(input)
        val format = when {
            bytes.startsWithBytes(0x50, 0x4B, 0x03, 0x04) -> {
                XlsxSheetReader.read(bytes, ::parseRow)
                "엑셀(.xlsx)"
            }
            else -> {
                val delimiter = DelimitedTableReader.read(bytes, ::parseRow)
                if (fileName?.endsWith(".txt", ignoreCase = true) == true) "TXT ($delimiter)" else delimiter
            }
        }
        requireNotNull(columns)
        return if (columns?.selfExport == true) "오픈가계부 $format" else format
    }

    private fun parseRow(row: List<String>) {
        if (row.all { it.isBlank() }) return
        val schema = columns
        if (schema == null) {
            columns = Columns(row.map { it.key().replace(" ", "") }).takeIf { it.valid }
            return
        }
        fun field(index: Int) = row.getOrNull(index).orEmpty().trim()
        fun text(index: Int): String {
            val value = row.getOrNull(index).orEmpty()
            // Undo BudgetBackupManager.escape only on our own export.
            if (schema.selfExport && value.startsWith("'") && value.drop(1).trimStart().firstOrNull() in listOf('=', '+', '-', '@')) {
                return value.drop(1)
            }
            return if (schema.selfExport) value else value.trim()
        }
        val type = when (field(schema.type).lowercase().replace(" ", "")) {
            "수입", "income" -> TransactionType.INCOME
            "지출", "expense", "expenses" -> TransactionType.EXPENSE
            "이체", "이체-출금", "이체출금", "이체지출", "transfer", "transfer-out" -> TransactionType.TRANSFER
            "이체-입금", "이체입금", "transfer-in" -> {
                transferIns++
                return
            }
            else -> null
        }
        val account = text(schema.account).trim()
        val category = text(schema.category).trim()
        val transfer = type == TransactionType.TRANSFER
        val to = if (transfer) text(schema.destination).trim().ifBlank { category } else null
        val date = parseDate(field(schema.date))
        val amount = parseAmount(field(schema.amount))
        if (type == null || date == null || amount == null || account.isBlank() ||
            (to != null && (to.isBlank() || to.key() == account.key()))) {
            skipped++
            return
        }
        val subcategory = field(schema.subcategory)
        val title = text(schema.title)
        val tags = field(schema.tags)
        val memo = if (tags.isEmpty()) text(schema.memo) else
            listOf(text(schema.memo), tags).filter { it.isNotBlank() }.joinToString("\n")
        val note = if (title.isNotBlank() && subcategory.isNotBlank()) {
            listOf(memo, "[$subcategory]").filter { it.isNotBlank() }.joinToString(" ")
        } else memo
        if (records.size >= 100_000) throw ImportSizeException()
        records += ImportedLedgerRecord(
            date.atZone(zone).toInstant().toEpochMilli(), type, amount, account, to,
            category.takeIf { !transfer && it.isNotBlank() }, title.ifBlank { subcategory }, note,
            field(schema.installments).toIntOrNull()?.takeIf { it > 0 },
        )
    }

    private class Columns(header: List<String>) {
        // 편한가계부의 두 번째 자산 열은 계좌명이 아닌 금액이다.
        private val indices = mutableMapOf<String, Int>().apply {
            header.forEachIndexed { index, name -> putIfAbsent(name, index) }
        }
        private fun column(vararg aliases: String) = aliases.firstNotNullOfOrNull { indices[it] } ?: -1
        val date = column("날짜", "일자", "date")
        val account = column("자산", "계좌", "결제수단", "account")
        val category = column("분류", "대분류", "카테고리", "category")
        val subcategory = column("소분류", "subcategory")
        val title = column("내용", "적요", "내역", "note", "contents")
        val amount = column("금액(원화)", "원화", "krw", "금액", "amount")
        val type = column("수입/지출", "타입", "유형", "구분", "income/expense", "type")
        val memo = column("메모", "설명", "description", "memo")
        val tags = column("태그", "tags")
        val destination = column("입금자산")
        val installments = column("할부")
        val selfExport = destination >= 0 && installments >= 0 && column("출처") >= 0
        val valid = date >= 0 && account >= 0 && amount >= 0 && type >= 0
    }
}

private val amountPattern = Regex("""[+-]?(?:\d+|\d{1,3}(?:,\d{3})+)(?:\.\d+)?(?:[eE][+-]?\d{1,2})?""")

private fun parseAmount(text: String): Long? {
    if (text.length > 64) return null
    val number = text.filterNot { it.isWhitespace() || it in "₩￦원" }
    if (!amountPattern.matches(number)) return null
    return try {
        number.replace(",", "").toBigDecimal().abs().longValueExact().takeIf { it in 1..MAX_TRANSACTION_AMOUNT }
    } catch (_: ArithmeticException) {
        null
    }
}

private fun dateFormatter(pattern: String): DateTimeFormatter = DateTimeFormatterBuilder()
    .appendPattern("$pattern[ H:mm[:ss]]")
    .parseDefaulting(ChronoField.HOUR_OF_DAY, 0)
    .parseDefaulting(ChronoField.MINUTE_OF_HOUR, 0)
    .toFormatter(Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)

private val yearFirst = dateFormatter("uuuu-M-d")
private val monthFirst = dateFormatter("M-d-uuuu")
private val excelEpoch = LocalDate.of(1899, 12, 30).atStartOfDay()
private val serialPattern = Regex("""\d{1,7}(?:\.\d+)?""")

private fun parseDate(text: String): LocalDateTime? {
    if (text.length > 40) return null
    if (serialPattern.matches(text)) {
        val serial = text.toDouble()
        if (serial !in 1.0..<2_958_466.0) return null
        return excelEpoch.plus((serial * 86_400_000).roundToLong(), ChronoUnit.MILLIS)
    }
    val normalized = text.replace('.', '-').replace('/', '-')
    return try {
        LocalDateTime.parse(normalized, if (normalized.indexOf('-') == 4) yearFirst else monthFirst)
            .takeIf { it.year in 1..9999 }
    } catch (_: DateTimeParseException) {
        null
    }
}
