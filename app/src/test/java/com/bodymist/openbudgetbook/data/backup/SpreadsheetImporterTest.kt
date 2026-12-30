package com.bodymist.openbudgetbook.data.backup

import androidx.room.Room
import com.bodymist.openbudgetbook.data.db.*
import com.bodymist.openbudgetbook.data.seed.DatabaseSeeder
import com.bodymist.openbudgetbook.ui.common.DateFormatters
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class SpreadsheetImporterTest {
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BudgetDatabase::class.java).build()
    private val importer = SpreadsheetImporter(db)
    private val header = "날짜,자산,분류,내용,금액,수입/지출,메모"
    private val line = "2025-12-21 12:00:00,은행,식비,점심,12500,지출,회사"

    @After fun close() = db.close()

    private suspend fun preview(text: String) = importer.previewImport(text.byteInputStream(), "book.csv")

    @Test fun utf16LittleEndianTsvSkipsIncomingTransferAndPreservesSubcategory() = runBlocking {
        val file = "\uFEFF날짜\t자산\t대분류\t소분류\t내용\t원화\t수입/지출\t메모\r\n" +
            "2025.12.21 12:00\t통장\t식비\t점심\t식당\t-₩12,500.0 원\t지출\t모임\r\n" +
            "2025.12.21\t통장\t급여\t연말상여\t\t500000\t수입\t\r\n" +
            "2025/12/21 14:30\t통장\t현금\t\t인출\t10000\t이체-출금\t\r\n" +
            "2025/12/21 14:30\t현금\t통장\t\t인출\t10000\t이체-입금\t\r\n"
        val data = importer.previewImport(file.byteInputStream(Charsets.UTF_16LE), "book.tsv")
        assertEquals("TSV", data.sourceFormatLabel)
        assertEquals(3, data.totalParsedCount)
        assertEquals(1, data.incomeCount)
        assertEquals(1, data.expenseCount)
        assertEquals(1, data.transferCount)
        assertEquals(1, data.skippedTransferInCount)
        assertEquals(0, data.skippedRowCount)
        assertEquals(listOf("통장", "현금"), data.newAccountNames)
        assertEquals(listOf("식비" to CategoryType.EXPENSE, "급여" to CategoryType.INCOME), data.newCategoryPairs)
        assertEquals(12500L, data.records[0].amount)
        assertEquals("모임 [점심]", data.records[0].memo)
        assertEquals("연말상여", data.records[1].title)
        assertEquals(SpreadsheetImportResult(3, 0), importer.executeImport(data))
        val accounts = db.accountDao().getAll().associate { it.id to it.name }
        val transfer = db.transactionDao().getAll().single { it.type == TransactionType.TRANSFER }
        assertEquals("통장", accounts[transfer.accountId])
        assertEquals("현금", accounts[transfer.toAccountId])
        assertNull(transfer.categoryId)
        assertEquals("2025-12", transfer.yearMonth)
        assertEquals(TransactionSource.IMPORT, transfer.source)
    }

    @Test fun utf8BomQuotesNewlinesAndBlankLines() = runBlocking {
        val data = preview("\uFEFF\r\n$header\r\n2025-12-21,\"카드,1\",문화,\"책 \"\"가계부\"\"\",\"12,500\",지출,\"줄1\r\n줄2\"")
        val row = data.records.single()
        assertEquals("카드,1", row.account)
        assertEquals("책 \"가계부\"", row.title)
        assertEquals("줄1\r\n줄2", row.memo)
        assertEquals(12500L, row.amount)
    }

    @Test fun koreanExcelCodePageAndUtf16BigEndianText() = runBlocking {
        val text = "일자;계좌;카테고리;적요;금액(원화);구분;설명\r2025/12/21;지갑;식비;뷁;2000;지출;아침"
        val cp949 = importer.previewImport(text.byteInputStream(Charset.forName("x-windows-949")), "book.csv")
        val utf16 = importer.previewImport(("\uFEFF" + text).byteInputStream(Charsets.UTF_16BE), "book.txt")
        assertEquals(cp949.records, utf16.records)
        assertEquals("뷁", cp949.records.single().title)
        assertEquals("아침", cp949.records.single().memo)
        assertTrue(utf16.sourceFormatLabel.contains("TXT"))
    }

    @Test fun englishSchemaPrefersKrwAndSupportsMonthFirstDates() = runBlocking {
        val data = preview(
            "Date,Account,Category,Subcategory,Note,KRW,Income/Expense,Description,Amount,Currency\n" +
                "12/21/2025 14:35:11,Wallet,Food,Snack,Store,1400,Expenses,Cash,1,USD\n" +
                "12/21/2025,Bank,Work,,Salary,50000,Income,,50000,KRW",
        )
        assertEquals(1400L, data.records.first().amount)
        assertEquals("Cash [Snack]", data.records.first().memo)
        assertEquals(1, data.incomeCount)
        assertEquals(1, data.expenseCount)
        assertEquals(LocalDateTime.of(2025, 12, 21, 14, 35, 11),
            DateFormatters.toLocalDateTime(data.records.first().dateEpochMillis))
        assertEquals(LocalDateTime.of(2025, 12, 21, 0, 0), DateFormatters.toLocalDateTime(data.records.last().dateEpochMillis))
    }

    @Test fun allTransferAliasesUseExplicitDestinationFirst() = runBlocking {
        val types = listOf("이체", "이체-출금", "이체출금", "이체지출", "Transfer", "Transfer-Out",
            "이체-입금", "이체입금", "Transfer-In")
        val data = preview("date,account,category,입금자산,contents,amount,type\n" +
            types.joinToString("\n") { "46012,From,Ignore,To,move,30,$it" })
        assertEquals(6, data.transferCount)
        assertEquals(3, data.skippedTransferInCount)
        assertEquals(listOf("From", "To"), data.newAccountNames)
        assertTrue(data.records.all { it.toAccount == "To" && it.title == "move" && it.category == null })
    }

    @Test fun invalidRowsDoNotCreateAccountsOrChangeAmounts() = runBlocking {
        val data = preview("일자,결제수단,대분류,내역,금액,타입\n" +
            listOf("2025-02-29,카드,식비,오류,100,지출", "2025-01-31,카드,식비,오류,0,지출",
                "2025-01-31,카드,식비,오류,12.7,지출", "2025-01-31,카드,식비,오류,1000000000000000,지출",
                "2025-01-31,카드,식비,오류,100,취소", "2025-01-31,,식비,오류,100,지출",
                "2025-01-31,Card,card,오류,100,이체", "2025-01-31,카드,,오류,100,이체",
                "2025-01-31,지갑,,기타,999999999999999,지출").joinToString("\n"))
        assertEquals(8, data.skippedRowCount)
        assertEquals(listOf("지갑"), data.newAccountNames)
        assertNull(data.records.single().category)
        assertEquals(999_999_999_999_999L, data.records.single().amount)
    }

    @Test fun oleSignatureOverridesMisleadingExtension() {
        val error = assertThrows(UnsupportedLegacyXlsException::class.java) {
            runBlocking {
                importer.previewImport(byteArrayOf(0xd0.toByte(), 0xcf.toByte(), 0x11, 0xe0.toByte()).inputStream(), "a.csv")
            }
        }
        assertEquals("구형 엑셀(.xls) 파일입니다. 엑셀이나 구글 스프레드시트에서 .xlsx 또는 .csv/.tsv 형식으로 다시 저장한 뒤 가져와 주세요.",
            error.message)
    }

    @Test fun rejectsUnknownSchemaAndUnterminatedQuotedFields() {
        for (text in listOf("", "date,name,count\n2025-11-11,a,2", "$header\n$line\n\"broken")) {
            assertThrows(IllegalArgumentException::class.java) { runBlocking { preview(text) } }
        }
    }

    @Test fun oversizedInputFailsBeforeOpeningATransaction() {
        val input = object : java.io.InputStream() {
            override fun read() = 'x'.code
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                buffer.fill('x'.code.toByte(), offset, offset + length)
                return length
            }
        }
        assertThrows(ImportSizeException::class.java) { runBlocking { importer.previewImport(input) } }
    }

    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { output ->
        ZipOutputStream(output).use { zip ->
            for ((path, xml) in files) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray())
                zip.closeEntry()
            }
        }
    }.toByteArray()

    // 합성 ZIP의 각 데이터 설명자에서 두 크기를 64비트로 늘리고 중앙 디렉터리 위치를 보정한다.
    private fun streamingZip(vararg files: Pair<String, String>): ByteArray {
        val bytes = zip(*files)
        val source = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val output = ByteBuffer.allocate(bytes.size + files.size * 8).order(ByteOrder.LITTLE_ENDIAN)
        val end = bytes.size - 22
        val directory = source.getInt(end + 16)
        var entry = directory
        for ((path, _) in files) {
            val offset = source.getInt(entry + 42)
            val descriptor = offset + 30 + path.length + source.getInt(entry + 20)
            check(source.getInt(descriptor) == 0x08074b50)
            source.putInt(entry + 42, output.position())
            source.putShort(offset + 4, 45)
            source.putShort(offset + 6, 8)
            source.putShort(entry + 8, 8)
            output.put(bytes, offset, descriptor + 8 - offset)
            output.putLong(source.getInt(descriptor + 8).toLong())
            output.putLong(source.getInt(descriptor + 12).toLong())
            entry += 46 + path.length
        }
        source.putInt(end + 16, output.position())
        return output.put(bytes, directory, bytes.size - directory).array()
    }

    @Test fun streamingXlsxUsesFirstAccountAndMatchesExistingCategories() = runBlocking {
        DatabaseSeeder(db).seedIfNeeded()
        val labels = "날짜,자산,분류,소분류,내용,KRW,수입/지출,태그,메모,금액,화폐,자산".split(",")
        val strings = labels + listOf("합성통장", "🍜 식비", "☕커피", "합성지갑", "지출", "이체출금")
        fun row(n: Int, category: Int, type: Int) = """
            <row r="$n"><c r="A$n" t="n"><v>46382.660238020835</v></c>
            <c r="B$n" t="s"><v>12</v></c><c r="C$n" t="s"><v>$category</v></c>
            <c r="D$n" t="b"><v>1</v></c><c r="E$n" t="e"><v>#N/A</v></c>
            <c r="F$n" t="n"><v>50000.0</v></c><c r="G$n" t="s"><v>$type</v></c>
            <c r="H$n" t="str"><v>#시험</v></c><c r="I$n" t="inlineStr"><is><t>기록</t></is></c>
            <c r="L$n" t="n"><v>50000.0</v></c></row>
        """
        val cells = labels.indices.joinToString("") { """<c t="s"><v>$it</v></c>""" }
        val file = streamingZip(
            "xl/worksheets/sheet1.xml" to "<worksheet><sheetData><row>$cells</row>" +
                row(2, 13, 16) + row(3, 14, 16) + row(4, 15, 17) + "</sheetData></worksheet>",
            "xl/workbook.xml" to """<workbook xmlns:r="urn:relations"><sheets><sheet r:id="rId1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""",
            "xl/sharedStrings.xml" to strings.joinToString("", "<sst>", "</sst>") { "<si><t>$it</t></si>" },
        )
        val data = importer.previewImport(file.inputStream())
        assertEquals(0, data.skippedRowCount)
        assertEquals(listOf("합성통장", "합성지갑"), data.newAccountNames)
        assertEquals(listOf("☕커피" to CategoryType.EXPENSE), data.newCategoryPairs)
        assertEquals("합성지갑", data.records.single { it.type == TransactionType.TRANSFER }.toAccount)
        val first = data.records.first()
        assertEquals(50000L, first.amount)
        assertEquals("기록\n#시험", first.memo)
        assertEquals("", first.title)
        assertEquals(LocalDateTime.of(2026, 12, 26, 15, 50, 44, 565000000), DateFormatters.toLocalDateTime(first.dateEpochMillis))
        assertEquals(3, importer.executeImport(data).insertedCount)
        val categories = db.categoryDao().getAll().associate { it.id to it.name }
        assertEquals(setOf("식비", "☕커피"), db.transactionDao().getAll().mapNotNull { categories[it.categoryId] }.toSet())
    }

    @Test fun decoratedCategoryKeepsItsNameAndStyleAndWinsOverPlainMatch() = runBlocking {
        val decorated = line.replace("식비", "🍜 식비")
        importer.executeImport(preview("$header\n$decorated\n$line"))
        val category = db.categoryDao().getAll().single { it.name == "🍜 식비" }
        val style = DatabaseSeeder.EXPENSE_CATEGORIES.first { it.name == "식비" }
        assertEquals(style.iconKey, category.iconKey)
        assertEquals(style.colorHex, category.colorHex)
        val next = preview("$header\n" + decorated.replace("점심", "저녁"))
        assertTrue(next.newCategoryPairs.isEmpty())
        importer.executeImport(next)
        assertEquals(category.id, db.transactionDao().getAll().single { it.title == "저녁" }.categoryId)
    }

    @Test fun parserCloseDoesNotCloseArchiveAndLimitStillApplies() {
        val file = zip("first" to "abc", "second" to "de")
        java.util.zip.ZipInputStream(file.inputStream()).use { archive ->
            assertEquals("first", archive.nextEntry.name)
            XlsxSheetReader.LimitedInput(archive, 3).use { assertEquals("abc", it.readBytes().decodeToString()) }
            assertEquals("second", archive.nextEntry.name)
            assertThrows(ImportSizeException::class.java) { XlsxSheetReader.LimitedInput(archive, 1).readBytes() }
        }
    }

    @Test fun rejectsDocumentTypeBeforeReadingCells() {
        val xml = """<!DOCTYPE worksheet [<!ENTITY x "abc">]><worksheet><row/></worksheet>"""
        assertThrows(IllegalArgumentException::class.java) {
            XlsxSheetReader.read(zip("xl/worksheets/sheet1.xml" to xml)) { fail() }
        }
    }

    @Test fun xlsxWithSparseRowsSharedRichTextAndSerialDate() = runBlocking {
        val sheet = """
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
              <row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1" t="s"><v>1</v></c>
                <c r="D1" t="s"><v>2</v></c><c r="E1" t="s"><v>3</v></c>
                <c r="F1" t="s"><v>4</v></c><c r="AA1" t="s"><v>5</v></c></row>
              <row r="3"><c r="A3"><v>46012.5</v></c><c r="C3" t="s"><v>6</v></c>
                <c r="D3" t="inlineStr"><is><t>식비</t></is></c>
                <c r="E3" t="str"><v>점심</v></c><c r="F3" t="n"><v>12500.0</v></c>
                <c r="AA3" t="s"><v>7</v></c></row>
            </sheetData></worksheet>
        """.trimIndent()
        val strings = "<sst>" + header.split(",").take(6).joinToString("") { "<si><t>$it</t></si>" } +
            "<si><r><t>신용</t></r><r><t>카드</t></r></si><si><t>지출</t></si></sst>"
        val file = zip("xl/worksheets/sheet1.xml" to sheet, "xl/sharedStrings.xml" to strings)
        val data = importer.previewImport(file.inputStream(), "no-extension")
        val row = data.records.single()
        assertEquals("신용카드", row.account)
        assertEquals("점심", row.title)
        assertEquals("식비", row.category)
        assertEquals(12500L, row.amount)
        assertEquals(LocalDateTime.of(2025, 12, 21, 12, 0), DateFormatters.toLocalDateTime(row.dateEpochMillis))
    }

    @Test fun xlsxResolvesFirstWorkbookRelationshipWithoutSharedStrings() = runBlocking {
        fun xmlRow(line: String) = "<row>" + line.split(",").joinToString("") {
            "<c t=\"inlineStr\"><is><t>$it</t></is></c>"
        } + "</row>"
        val bytes = zip(
            "xl/worksheets/sheet1.xml" to "<worksheet/>",
            "xl/worksheets/sheet2.xml" to "<worksheet><sheetData>" + xmlRow(header) + xmlRow(line) + "</sheetData></worksheet>",
            "xl/_rels/workbook.xml.rels" to """<Relationships><Relationship Id="rId2" Target="worksheets/sheet2.xml"/></Relationships>""",
            "xl/workbook.xml" to """<workbook xmlns:r="urn:relations"><sheets><sheet r:id="rId2"/><sheet r:id="rId1"/></sheets></workbook>""",
        )
        val data = importer.previewImport(bytes.inputStream(), "test.xlsx")
        assertEquals("점심", data.records.single().title)
    }

    @Test fun reimportsActualSelfExportWithInstallmentsAndEscapedText() = runBlocking {
        val date = DateFormatters.toEpochMillis(LocalDateTime.of(2025, 12, 21, 12, 0))
        val purchase = TransactionEntity(type = TransactionType.EXPENSE, amount = 1000, dateEpochMillis = date,
            yearMonth = "2025-12", accountId = 1, categoryId = 1, title = "=1+1", memo = " @memo\r\n\"comma,\"",
            installmentMonths = 3, source = TransactionSource.NOTIFICATION)
        val snapshot = BudgetBackupSnapshot(
            exportedAt = 1, accountGroups = listOf(AccountGroupEntity(1, "은행", AccountGroupType.BANK)),
            accounts = listOf(AccountEntity(1, 1, "통장"), AccountEntity(2, 1, "두번째,통장")),
            categories = listOf(CategoryEntity(1, "식비", CategoryType.EXPENSE, "food", 0xFF009900)),
            transactions = listOf(purchase, purchase.copy(type = TransactionType.TRANSFER,
                title = "송금", toAccountId = 2, categoryId = null, installmentMonths = null)), budgets = emptyList(),
        )
        val output = ByteArrayOutputStream()
        BudgetBackupManager.writeCsv(snapshot, output)
        val data = importer.previewImport(output.toByteArray().inputStream(), "export.csv")
        assertEquals(2, importer.executeImport(data).insertedCount)
        val imported = db.transactionDao().getAll()
        val expense = imported.single { it.type == TransactionType.EXPENSE }
        assertEquals(purchase.title, expense.title)
        assertEquals(purchase.memo, expense.memo)
        assertEquals(3, expense.installmentMonths)
        assertEquals(TransactionSource.IMPORT, expense.source)
        val destination = imported.single { it.type == TransactionType.TRANSFER }.toAccountId
        assertEquals("두번째,통장", db.accountDao().getById(checkNotNull(destination))?.name)
        assertEquals(2, importer.previewImport(output.toByteArray().inputStream(), "export.csv").duplicateCount)
    }

    @Test fun infersAndReusesGroupsAndSeparatesIncomeFromExpenseCategories() = runBlocking {
        val expected = mapOf("체크카드" to AccountGroupType.DEBIT_CARD, "신용" to AccountGroupType.CREDIT_CARD,
            "삼성카드" to AccountGroupType.CREDIT_CARD, "현금" to AccountGroupType.CASH, "지갑" to AccountGroupType.CASH,
            "주택대출" to AccountGroupType.LOAN, "적금" to AccountGroupType.SAVINGS, "예금" to AccountGroupType.SAVINGS,
            "저축" to AccountGroupType.SAVINGS, "투자" to AccountGroupType.SAVINGS, "주식" to AccountGroupType.SAVINGS,
            "Bank" to AccountGroupType.BANK)
        val groupId = db.accountGroupDao().insert(AccountGroupEntity(name = "기존", type = AccountGroupType.BANK))
        val data = preview("$header\n" + expected.keys.joinToString("\n") { line.replace("은행", it) } +
            "\n" + line.replace("은행", " bank ").replace("지출", "수입"))
        assertEquals(expected.keys.toList(), data.newAccountNames)
        assertTrue(db.accountDao().getAll().isEmpty())
        importer.executeImport(data)
        val groups = db.accountGroupDao().getAll().associate { it.id to it.type }
        assertEquals(6, groups.size)
        val accounts = db.accountDao().getAll()
        assertEquals(expected, accounts.associate { it.name to groups[it.groupId] })
        assertEquals(groupId, accounts.single { it.name == "Bank" }.groupId)
        assertEquals(setOf("신용", "삼성카드"), accounts.filter { it.isCreditCard }.map { it.name }.toSet())
        assertEquals(setOf(CategoryType.EXPENSE, CategoryType.INCOME), db.categoryDao().getAll().map { it.type }.toSet())
    }

    @Test fun duplicatesMatchExistingRowsAndAreRecheckedAtConfirmation() = runBlocking {
        val first = preview("$header\n" + line.replace("은행", "Bank").replace("식비", "Food"))
        assertEquals(0, first.duplicateCount)
        assertEquals(SpreadsheetImportResult(1, 0), importer.executeImport(first))
        assertEquals(SpreadsheetImportResult(0, 1), importer.executeImport(first))
        val same = line.replace("은행", " bank ").replace("식비", "FOOD")
        val data = preview("$header\n$same\n" + same.replace("점심", "저녁") + "\n" +
            same.replace("FOOD", "카페").replace("회사", "개인"))
        assertEquals(2, data.duplicateCount)
        assertEquals(1, data.withoutDuplicates.totalParsedCount)
        assertTrue(data.withoutDuplicates.newCategoryPairs.isEmpty())
        assertTrue(data.newAccountNames.isEmpty())
        assertEquals(SpreadsheetImportResult(1, 2), importer.executeImport(data))
        assertEquals(1, db.categoryDao().count())
        assertEquals(SpreadsheetImportResult(3, 0), importer.executeImport(data, skipDuplicates = false))
        assertEquals(5, db.transactionDao().getAll().size)
        assertEquals(2, db.categoryDao().count())
        assertEquals(1, db.accountDao().count())
    }

    @Test fun transferDestinationIsPartOfDuplicateKey() = runBlocking {
        val transfer = "46012,A,B,이체,300,이체,"
        importer.executeImport(preview("$header\n$transfer"))
        val data = preview("$header\n$transfer\n" + transfer.replace(",B,", ",C,"))
        assertEquals(1, data.duplicateCount)
        assertEquals(SpreadsheetImportResult(1, 1), importer.executeImport(data))
        assertEquals(3, db.accountDao().count())
    }

    @Test fun capacityFailureRollsBackAllNewGroupsAccountsCategoriesAndTransactions() = runBlocking {
        val id = db.accountGroupDao().insert(AccountGroupEntity(name = "은행", type = AccountGroupType.BANK))
        // The first 500 entries are flushed to Room before the last one exceeds capacity.
        db.accountDao().insert(AccountEntity(groupId = id, name = "기존", initialBalance = Long.MAX_VALUE - 500 * 12500L))
        val data = preview("$header\n" + (1..501).joinToString("\n") {
            line.replace("은행", "카드").replace("점심", "점심$it")
        })
        val failure = runCatching { importer.executeImport(data) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertEquals(1, db.accountGroupDao().count())
        assertEquals("기존", db.accountDao().getAll().single().name)
        assertEquals(0, db.categoryDao().count())
        assertTrue(db.transactionDao().getAll().isEmpty())
    }
}
