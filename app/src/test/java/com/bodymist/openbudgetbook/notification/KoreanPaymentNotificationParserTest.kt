package com.bodymist.openbudgetbook.notification

import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.CategoryEntity
import com.bodymist.openbudgetbook.data.db.CategoryType
import com.bodymist.openbudgetbook.data.db.TransactionType
import org.junit.Assert.*
import org.junit.Test

class KoreanPaymentNotificationParserTest {
    private val parser = KoreanPaymentNotificationParser

    private fun checkPayment(
        pkg: String, title: String, body: String, amount: Long, merchant: String, hint: String?,
        type: TransactionType = TransactionType.EXPENSE, months: Int? = null,
    ) {
        val result = requireNotNull(parser.parse(pkg, title, body)) { body }
        assertEquals(amount, result.amount)
        assertEquals(type, result.type)
        assertEquals(merchant, result.merchant)
        assertEquals(hint, result.cardOrAccountHint)
        assertEquals(months, result.installmentMonths)
        assertTrue(result.confidence in 1..100)
    }

    @Test fun samsung() = checkPayment("kr.co.samsungcard.mpocket", "삼성카드 승인",
        "삼성카드(1234) 김*수님\n12,500원 일시불\n12/21 14:30 스타벅스 강남점 누적 50,000원",
        12500, "스타벅스 강남점", "삼성카드")

    @Test fun shinhan() = checkPayment("com.shcard.smartpay", "신한SOL페이", "체크승인 12,500 원 GS25 역삼점",
        12500, "GS25 역삼점", "신한카드")

    @Test fun hyundaiOverseas() = checkPayment("com.hyundaicard.appcard", "현대카드 해외승인",
        "KRW 12,500 12/21 14:30 AMAZON", 12500, "AMAZON", "현대카드")

    @Test fun kbInstallments() = checkPayment("com.kbcard.cxh.appcard", "KB Pay", "KB국민카드 승인 300,000원 3개월 할부 쿠팡",
        300000, "쿠팡", "KB국민카드", months = 3)

    @Test fun kakaobankDeposit() = checkPayment("com.kakaobank.channel", "카카오뱅크 입금",
        "홍길동 12500원 잔액 1,234,567원", 12500, "홍길동", "카카오뱅크", TransactionType.INCOME)

    @Test fun kakaobankWithdrawal() = checkPayment("com.kakaobank.channel", "카카오뱅크",
        "3333-01-1234567 이체출금 25,000원 배달의민족\n잔액: 421,390원", 25000, "배달의민족", "카카오뱅크")

    @Test fun tossSalary() = checkPayment("viva.republica.toss", "토스", "이체입금 3,000,000원 급여",
        3000000, "급여", "토스", TransactionType.INCOME)

    @Test fun naverPay() = checkPayment("com.naverfin.payapp", "네이버페이 결제 완료", "메가커피 4,500원",
        4500, "메가커피", "네이버페이")

    @Test fun woori() = checkPayment("com.wooricard.smartapp", "우리카드", "승인 90,000원 이마트 3개월",
        90000, "이마트", "우리카드", months = 3)

    @Test fun hana() = checkPayment("com.hanaskcard.paycla", "하나페이", "일시불 6000원 투썸플레이스",
        6000, "투썸플레이스", "하나카드")

    @Test fun lotte() = checkPayment("com.lcacApp", "디지로카", "세븐일레븐 1,500원 승인",
        1500, "세븐일레븐", "롯데카드")

    @Test fun bc() = checkPayment("kvp.jjy.MispAndroid320", "페이북", "12/22 09:05 카카오T 결제 10,000원",
        10000, "카카오T", "BC카드")

    @Test fun nhBalanceFirst() = checkPayment("nh.smart.banking", "NH농협은행", "잔액 2,300,000원 출금 30,000원 주유소",
        30000, "주유소", "NH농협은행")

    @Test fun genericText() = checkPayment("sms", "", "[Web발신]\n신한카드 승인 12/21 14:30 이마트 12,500원 일시불",
        12500, "이마트", "신한카드")

    @Test fun genericRefund() = checkPayment("other", "", "환급 5,000원 국세청",
        5000, "국세청", null, TransactionType.INCOME)

    @Test fun shortCardName() = checkPayment("sms", "", "[Web발신] 삼성1234승인 최*훈님 8,300원 일시불 12/21 13:50 식당",
        8300, "식당", "삼성카드")

    @Test fun bankPhrasing() = checkPayment("com.kbankwith.smartbank", "케이뱅크 입출금 알림",
        "1,000원이 출금됐어요. CU 잔액 999원", 1000, "CU", "케이뱅크")

    @Test fun packageHintsWhenTitleOmitsIssuer() {
        mapOf(
            "com.wooribank.smart.npib" to "우리은행",
            "nh.smart.card" to "NH농협카드",
            "com.shinhan.sbanking" to "신한은행",
            "com.kbstar.kbbank" to "KB국민은행",
            "com.kakaopay.app" to "카카오페이",
            "com.samsung.android.spay" to "삼성월렛",
        ).forEach { (pkg, hint) ->
            checkPayment(pkg, "결제", "상점 1,500원", 1500, "상점", hint)
        }
    }

    @Test fun rejectsNonTransactions() {
        for (message in listOf("취소", "승인거절", "인증번호 392002", "OTP", "(광고)", "이벤트", "잔액 부족", "한도 안내",
            "결제 예정", "승인 실패", "인증 번호", "결제 요청")) {
            assertNull(message, parser.parse("com.shcard.smartpay", message, "신한카드 승인 12,500원"))
        }
        for (body in listOf("결제 잔액 123,456원", "입금 0원", "출금 9223372036854775808원", "승인 12,50원",
            "결제 1,000원 2,000원", "커피 12,500원", "USD 12.50 승인", "결제 12.50원")) {
            assertNull(body, parser.parse("other", "", body))
        }
    }

    @Test fun accountMatchIsUnambiguous() {
        val card = AccountEntity(1, 1, "KB 국민카드 생활비")
        val other = card.copy(id = 2, name = "국민카드 2")
        assertEquals(1L, parser.matchAccountId("KB국민카드", listOf(card, other.copy(isArchived = true))))
        assertNull(parser.matchAccountId("KB국민카드", listOf(card, other)))
        assertNull(parser.matchAccountId("신한카드", listOf(card)))
    }

    @Test fun categoryMatchesByNameAndDirection() {
        val categories = listOf("카페/간식", "마트/편의점", "식비", "교통/차량").mapIndexed { i, name ->
            CategoryEntity(i + 1L, name, CategoryType.EXPENSE, "etc", 0)
        }
        listOf(listOf("스타벅스", "투썸", "메가커피"), listOf("GS25", "CU", "세븐일레븐", "이마트", "쿠팡"),
            listOf("배달의민족", "요기요", "쿠팡이츠", "한식당"), listOf("카카오 T", "버스", "지하철", "주유소"))
            .forEachIndexed { index, merchants ->
                merchants.forEach {
                    assertEquals(it, index + 1L, parser.matchCategoryId(it, TransactionType.EXPENSE, categories))
                    assertNull(parser.matchCategoryId(it, TransactionType.INCOME, categories))
                }
            }
    }
}
