package com.bodymist.openbudgetbook

import com.bodymist.openbudgetbook.data.backup.BudgetBackupManager
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.seed.DatabaseSeeder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.time.Instant
import java.time.ZoneId
import java.time.YearMonth

class StoreAssetsValidationTest {
    private val root = generateSequence(File(requireNotNull(System.getProperty("user.dir"))).absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }

    @Test fun `데모 백업이 실제 복원 검증을 통과하고 촬영 구성을 포함한다`() {
        val snapshot = File(root, "store/onestore/sample-demo-backup.json").inputStream().use {
            BudgetBackupManager.readJson(it)
        }
        snapshot.validate()
        assertEquals(3, snapshot.accountGroups.size)
        assertEquals(setOf("급여 통장", "비상금 통장", "생활비 체크카드", "주력 신용카드", "현금"),
            snapshot.accounts.map { it.name }.toSet())
        val card = snapshot.accounts.single { it.isCreditCard }
        assertEquals(15, card.billingDay)
        assertEquals(25, card.paymentDay)
        val expectedMonths = (7..12).map { "2026-%02d".format(it) }.toSet()
        assertEquals(expectedMonths, snapshot.transactions.map { it.yearMonth }.toSet())
        expectedMonths.forEach { month ->
            val types = snapshot.transactions.filter { it.yearMonth == month }.map { it.type }.toSet()
            assertTrue(types.containsAll(listOf(TransactionType.INCOME, TransactionType.EXPENSE)))
        }
        val december = snapshot.transactions.filter { it.yearMonth == "2026-12" }
        assertTrue(december.size in 15..25)
        assertTrue(december.any { it.type == TransactionType.TRANSFER })
        val installment = december.single { it.installmentMonths != null }
        assertEquals(card.id, installment.accountId)
        assertEquals(3, installment.installmentMonths)
        snapshot.transactions.forEach {
            assertEquals(it.yearMonth, YearMonth.from(Instant.ofEpochMilli(it.dateEpochMillis)
                .atZone(ZoneId.of("Asia/Seoul"))).toString())
        }
        val defaults = DatabaseSeeder.EXPENSE_CATEGORIES + DatabaseSeeder.INCOME_CATEGORIES
        snapshot.categories.forEach { category ->
            assertTrue(defaults.any { it.name == category.name && it.iconKey == category.iconKey && it.colorHex == category.colorHex })
        }
        assertEquals(1, snapshot.budgets.count { it.yearMonth == "2026-12" && it.categoryId == null })
        assertTrue(snapshot.budgets.count { it.yearMonth == "2026-12" && it.categoryId != null } in 3..4)
    }

    @Test fun `스토어 아이콘과 배너의 PNG 규격이 올바르다`() {
        checkPng("icon-512x512.png", 512, 512)
        checkPng("banner-1024x578.png", 1024, 578)
    }

    @Test fun `실제 앱 스크린샷 여섯 장이 원스토어 PNG 규격을 지킨다`() {
        listOf("01-ledger.png", "02-stats-donut.png", "03-stats-trend.png", "04-assets.png",
            "05-notification-parser.png", "06-color-theme.png").forEach { name ->
            val file = File(root, "store/onestore/assets/screenshots/$name")
            assertTrue("스크린샷 누락: $name", file.isFile)
            assertTrue("스크린샷 용량 초과 또는 빈 파일: $name", file.length() in 33L..1_000_000L)
            val header = file.inputStream().use { it.readNBytes(24) }
            assertEquals("PNG 헤더 길이 오류: $name", 24, header.size)
            assertArrayEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
                header.copyOfRange(0, 8))
            val data = ByteBuffer.wrap(header)
            assertEquals(13, data.getInt(8))
            assertEquals("IHDR", header.copyOfRange(12, 16).decodeToString())
            assertTrue("스크린샷 너비 초과: $name", data.getInt(16) in 1..1300)
            assertTrue("스크린샷 높이 초과: $name", data.getInt(20) in 1..1300)
        }
    }

    private fun checkPng(name: String, width: Int, height: Int) {
        val file = File(root, "store/onestore/assets/$name")
        assertTrue("이미지 누락: $name", file.isFile)
        assertTrue("이미지 용량 초과 또는 빈 파일: $name", file.length() in 33L..1_000_000L)
        val header = file.inputStream().use { it.readNBytes(24) }
        assertArrayEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A), header.copyOfRange(0, 8))
        val data = ByteBuffer.wrap(header)
        assertEquals(13, data.getInt(8))
        assertEquals("IHDR", header.copyOfRange(12, 16).decodeToString())
        assertEquals(width, data.getInt(16))
        assertEquals(height, data.getInt(20))
    }

    @Test fun `필수 문서와 등록 문구가 존재하고 글자 수 제한을 지킨다`() {
        listOf("PRIVACY.md", "store/onestore/LISTING.md", "store/onestore/RELEASE_GUIDE.md").forEach {
            assertTrue("문서 누락 또는 빈 문서: $it", File(root, it).isFile && File(root, it).readText().isNotBlank())
        }
        val listing = File(root, "store/onestore/LISTING.md").readText().replace("\r\n", "\n")
        listOf("상품명" to 50, "한줄 설명" to 100, "상세 설명" to 1300).forEach { (name, limit) ->
            val match = requireNotNull(Regex("## ${Regex.escape(name)} \\((\\d+)자 / ${limit}자 이내\\)\\n\\n```text\\n([\\s\\S]*?)\\n```").find(listing))
            val content = match.groupValues[2]
            val count = content.codePointCount(0, content.length)
            assertTrue("글자 수 초과: $name", count in 1..limit)
            assertEquals("기재된 글자 수 불일치: $name", count, match.groupValues[1].toInt())
        }
    }
}
