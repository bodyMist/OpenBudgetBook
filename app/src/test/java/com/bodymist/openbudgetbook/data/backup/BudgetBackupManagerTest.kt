package com.bodymist.openbudgetbook.data.backup

import com.bodymist.openbudgetbook.data.db.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class BudgetBackupManagerTest {
    private val expense = TransactionEntity(
        7, TransactionType.EXPENSE, 12500, 1797836400000, "2026-12", 4, 3,
        title = "원두, \"겨울\"", memo = "첫 줄\r\n둘째 줄", installmentMonths = 3,
        source = TransactionSource.NOTIFICATION, createdAt = 123, updatedAt = 456,
    )
    private val backup = BudgetBackupSnapshot(
        exportedAt = 1234,
        accountGroups = listOf(AccountGroupEntity(1, "은행", AccountGroupType.BANK)),
        accounts = listOf(AccountEntity(2, 1, "통장", 42, memo = "용돈", isArchived = true),
            AccountEntity(3, 1, "신용,카드", -1500, true, 14, 25, 2)),
        categories = listOf(CategoryEntity(4, "카페", CategoryType.EXPENSE, "cafe", 0xFF00AA00)),
        transactions = listOf(expense, expense.copy(id = 8, type = TransactionType.TRANSFER, categoryId = null,
            accountId = 2, toAccountId = 3, title = "=1+1", memo = "", installmentMonths = null)),
        budgets = listOf(BudgetEntity(9, "2026-12", 4, 100000), BudgetEntity(10, "2027-01", null, 500000)),
    )

    private fun json(snapshot: BudgetBackupSnapshot) = ByteArrayOutputStream().also {
        BudgetBackupManager.writeJson(snapshot, it)
    }.toByteArray()

    @Test fun roundTrip() {
        val bytes = json(backup)
        assertTrue(bytes.decodeToString().contains("\n    \"schemaVersion\": 1"))
        assertEquals(backup, BudgetBackupManager.readJson(bytes.inputStream()))
    }

    @Test fun invalidSnapshotsRejectedBeforeRestore() {
        listOf(
            backup.copy(schemaVersion = 2),
            backup.copy(accounts = emptyList()),
            backup.copy(categories = emptyList()),
            backup.copy(transactions = listOf(expense.copy(amount = -1))),
            backup.copy(transactions = listOf(expense.copy(type = TransactionType.TRANSFER))),
            backup.copy(accounts = backup.accounts + backup.accounts.first()),
            backup.copy(budgets = backup.budgets + backup.budgets.last().copy(id = 37)),
        ).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) { BudgetBackupManager.readJson(json(invalid).inputStream()) }
        }
        assertThrows(IllegalArgumentException::class.java) { BudgetBackupManager.readJson("{}".byteInputStream()) }
    }

    @Test fun csvHasUtf8BomAndEscapedFields() {
        val output = ByteArrayOutputStream()
        BudgetBackupManager.writeCsv(backup, output)
        val bytes = output.toByteArray()
        assertArrayEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()), bytes.copyOf(3))
        val csv = bytes.decodeToString(3)
        assertTrue(csv.startsWith("날짜,유형,분류,자산,입금자산,금액,내용,메모,할부,출처\r\n"))
        assertTrue(csv.contains(",지출,카페,\"신용,카드\",,12500,\"원두, \"\"겨울\"\"\",\"첫 줄\r\n둘째 줄\",3,NOTIFICATION\r\n"))
        assertTrue(csv.endsWith(",이체,,통장,\"신용,카드\",12500,'=1+1,,,NOTIFICATION\r\n"))
    }
}
