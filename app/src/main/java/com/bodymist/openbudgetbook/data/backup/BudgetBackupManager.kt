@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.bodymist.openbudgetbook.data.backup

import androidx.room.withTransaction
import com.bodymist.openbudgetbook.data.db.BudgetDatabase
import com.bodymist.openbudgetbook.data.db.BudgetEntity
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.InputStream
import java.io.OutputStream
import java.time.DateTimeException
import java.time.format.DateTimeFormatter

class BudgetBackupManager(private val database: BudgetDatabase) {
    private suspend fun snapshot() = database.withTransaction {
        // BudgetDao only exposes per-month queries. Include months without any transactions, too.
        val budgets = database.openHelper.readableDatabase.query(
            "SELECT id, yearMonth, categoryId, amount FROM budgets ORDER BY id",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(BudgetEntity(cursor.getLong(0), cursor.getString(1),
                        if (cursor.isNull(2)) null else cursor.getLong(2), cursor.getLong(3)))
                }
            }
        }
        BudgetBackupSnapshot(
            exportedAt = System.currentTimeMillis(),
            accountGroups = database.accountGroupDao().getAll(),
            accounts = database.accountDao().getAll(),
            categories = database.categoryDao().getAll(),
            transactions = database.transactionDao().getAll(),
            budgets = budgets,
        )
    }

    suspend fun exportJson(outputStream: OutputStream) = withContext(Dispatchers.IO) {
        writeJson(snapshot(), outputStream)
    }

    suspend fun importJson(inputStream: InputStream): BackupImportResult = withContext(Dispatchers.IO) {
        val snapshot = try {
            readJson(inputStream)
        } catch (_: IllegalArgumentException) {
            return@withContext BackupImportResult.InvalidBackup
        } catch (_: DateTimeException) {
            return@withContext BackupImportResult.InvalidBackup
        }
        database.withTransaction {
            // clearAllTables() may checkpoint or vacuum. Keep all deletes in this transaction.
            val db = database.openHelper.writableDatabase
            for (table in listOf("pending_notifications", "budgets", "transactions", "categories", "accounts", "account_groups")) {
                db.execSQL("DELETE FROM $table")
            }
            database.accountGroupDao().insertAll(snapshot.accountGroups)
            snapshot.accounts.forEach { database.accountDao().insert(it) }
            database.categoryDao().insertAll(snapshot.categories)
            database.transactionDao().insertAll(snapshot.transactions)
            database.budgetDao().insertAll(snapshot.budgets)
        }
        BackupImportResult.Success(snapshot.transactions.size)
    }

    suspend fun exportCsv(outputStream: OutputStream) = withContext(Dispatchers.IO) {
        writeCsv(snapshot(), outputStream)
    }

    internal companion object {
        private val json = Json { prettyPrint = true; encodeDefaults = true }
        private val date = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        fun writeJson(snapshot: BudgetBackupSnapshot, output: OutputStream) {
            json.encodeToStream(snapshot, output)
        }

        fun readJson(input: InputStream) = json.decodeFromStream<BudgetBackupSnapshot>(input).also { it.validate() }

        fun writeCsv(snapshot: BudgetBackupSnapshot, output: OutputStream) {
            val accounts = snapshot.accounts.associate { it.id to it.name }
            val categories = snapshot.categories.associate { it.id to it.name }
            val writer = output.bufferedWriter(Charsets.UTF_8)
            writer.write("\uFEFF날짜,유형,분류,자산,입금자산,금액,내용,메모,할부,출처\r\n")
            for (tx in snapshot.transactions) {
                val type = when (tx.type) {
                    TransactionType.EXPENSE -> "지출"
                    TransactionType.INCOME -> "수입"
                    TransactionType.TRANSFER -> "이체"
                }
                val fields = listOf(
                    date.format(DateFormatters.toLocalDateTime(tx.dateEpochMillis)), type,
                    categories[tx.categoryId].orEmpty(), accounts[tx.accountId].orEmpty(),
                    accounts[tx.toAccountId].orEmpty(), tx.amount.toString(), tx.title, tx.memo,
                    tx.installmentMonths?.toString().orEmpty(), tx.source,
                )
                writer.write(fields.joinToString(",", transform = ::escape))
                writer.write("\r\n")
            }
            writer.flush()
        }

        private fun escape(field: String): String {
            // Prevent spreadsheet formula evaluation of pasted merchant names and memos.
            val value = if (field.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$field" else field
            return if (value.any { it in ",\"\r\n" }) "\"" + value.replace("\"", "\"\"") + "\"" else value
        }
    }
}
