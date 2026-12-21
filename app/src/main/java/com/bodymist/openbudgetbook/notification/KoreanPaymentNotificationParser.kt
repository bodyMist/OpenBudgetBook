package com.bodymist.openbudgetbook.notification

import com.bodymist.openbudgetbook.data.db.AccountEntity
import com.bodymist.openbudgetbook.data.db.CategoryEntity
import com.bodymist.openbudgetbook.data.db.TransactionType
import com.bodymist.openbudgetbook.data.repository.MAX_TRANSACTION_AMOUNT

data class ParsedPaymentNotification(
    val amount: Long,
    val type: TransactionType,
    val merchant: String,
    val cardOrAccountHint: String?,
    val installmentMonths: Int?,
    val confidence: Int,
)

object KoreanPaymentNotificationParser {
    private val apps = mapOf(
        "kr.co.samsungcard.mpocket" to "삼성카드",
        "com.shcard.smartpay" to "신한카드",
        "com.hyundaicard.appcard" to "현대카드",
        "com.kbcard.cxh.appcard" to "KB국민카드",
        "com.wooricard.smartapp" to "우리카드",
        "com.wooribank.smart.npib" to "우리은행",
        "com.hanaskcard.paycla" to "하나카드",
        "com.lcacApp" to "롯데카드",
        "nh.smart.card" to "NH농협카드",
        "nh.smart.banking" to "NH농협은행",
        "kvp.jjy.MispAndroid320" to "BC카드",
        "com.kakaobank.channel" to "카카오뱅크",
        "viva.republica.toss" to "토스",
        "com.kbankwith.smartbank" to "케이뱅크",
        "com.shinhan.sbanking" to "신한은행",
        "com.kbstar.kbbank" to "KB국민은행",
        "com.naverfin.payapp" to "네이버페이",
        "com.kakaopay.app" to "카카오페이",
        "com.samsung.android.spay" to "삼성월렛",
    )
    private val aliases = mapOf(
        "신한 SOL페이" to "신한카드", "신한SOL페이" to "신한카드", "SOL페이" to "신한카드", "KB Pay" to "KB국민카드",
        "KB페이" to "KB국민카드", "국민카드" to "KB국민카드", "우리WON카드" to "우리카드",
        "우리WON뱅킹" to "우리은행", "하나페이" to "하나카드", "디지로카" to "롯데카드",
        "농협카드" to "NH농협카드", "농협은행" to "NH농협은행", "페이북" to "BC카드",
        "토스뱅크" to "토스뱅크", "신한SOL뱅크" to "신한은행", "KB스타뱅킹" to "KB국민은행",
        "KB국민" to "KB국민카드", "국민은행" to "KB국민은행", "삼성페이" to "삼성월렛",
    )
    private val brands = (apps.values.associateWith { it } + aliases).entries.sortedByDescending { it.key.length }
    private val brandPattern = Regex(brands.joinToString("|") { Regex.escape(it.key) }, RegexOption.IGNORE_CASE)
    private val shortCard = Regex("""(?:삼성|신한|현대|우리|하나|롯데|국민|농협)(?=\s*\(?[\d*]{4}\)?(?:\s|승인|체크))""")
    private val rejection = Regex(
        "otp|인증|보안코드|광고|이벤트|취소|거절|실패|잔액부족|한도|미승인|승인불가|예정|요청|미결제|결제일(?!시불)|입금자명확인|수신거부",
        RegexOption.IGNORE_CASE,
    )
    private const val NUMBER = """(?:\d{1,3}(?:,\d{3})+|\d+)"""
    private const val MONEY = """(?<![\d,.])(?:KRW\s*$NUMBER(?![\d,.])(?:\s*원)?|$NUMBER\s*원)(?:[이을의](?=\s|입금|출금|결제))?"""
    private val amountPattern = Regex(MONEY, RegexOption.IGNORE_CASE)
    private val secondaryAmount = Regex(
        """(?:잔액|잔고|누적|누계|이용합계|총사용|출금가능|사용가능|이용누적|적립|할인|수수료)(?:금액|액)?\s*[:：]?\s*[+-]?\s*$MONEY""",
        RegexOption.IGNORE_CASE,
    )
    private val months = Regex("""(\d{1,3})\s*개월(?:\s*할부)?""")
    private val income = Regex("입금|환급|급여|월급")
    private val expense = Regex("승인|결제|출금")
    private val dateTime = Regex("""(?:\d{4}[-./])?\d{1,2}[/.-]\d{1,2}(?!\d)|(?:오전|오후)?\s*\d{1,2}:\d{2}(?::\d{2})?""")
    private val accountNumber = Regex("""(?<!\d)(?:[\d*]{2,6}-){1,3}[\d*]{3,8}(?!\d)|\(?[\d*]{4}\)?(?=\s|승인|$)""")
    private val noise = Regex(
        """\[Web발신]|[가-힣]\*+[가-힣]?님?|""" +
            """(?:해외|국내|체크|신용|카드|이체|간편|자동|교통카드)?(?:승인|결제|입금|출금|환급)""" +
            """(?:금액|내역|알림|완료|안내|처리)?(?:이?되었습니다|됐어요|되었어요|했습니다|했어요)?|""" +
            """일시불|무이자|할부|가맹점명?|이용내역|이용알림|이용금액|이용|거래알림|되었습니다|알림|완료|[\[\]():：|]""",
        RegexOption.IGNORE_CASE,
    )
    private val spaces = Regex("""\s+""")

    fun appName(packageName: String): String? = apps[packageName]

    fun parse(packageName: String, title: String, text: String): ParsedPaymentNotification? {
        if (title.length + text.length > 8192) return null
        val raw = "$title $text".replace(spaces, " ").trim()
        if (rejection.containsMatchIn(raw.replace(" ", ""))) return null
        val cleaned = raw.replace(secondaryAmount, " ").replace("입출금", " ")
            .replace(shortCard) { "${it.value}카드" }
        val known = apps[packageName]
        val detected = brandPattern.find(cleaned)?.value
        val hint = brands.firstOrNull { it.key.equals(detected, ignoreCase = true) }?.value ?: known
        val type = when {
            income.containsMatchIn(cleaned) -> TransactionType.INCOME
            expense.containsMatchIn(cleaned) -> TransactionType.EXPENSE
            cleaned.contains("[Web발신]") && hint?.endsWith("카드") == true -> TransactionType.EXPENSE
            (known != null || cleaned.contains("[Web발신]")) &&
                (cleaned.contains("일시불") || cleaned.contains("할부") || cleaned.contains("이용")) -> TransactionType.EXPENSE
            else -> return null
        }
        val money = amountPattern.findAll(cleaned).map { it.value.filter(Char::isDigit) }.distinct().singleOrNull()
        val amount = money?.toLongOrNull()?.takeIf { it in 1..MAX_TRANSACTION_AMOUNT } ?: return null
        val installment = months.find(cleaned)?.groupValues?.get(1)?.toInt()?.takeIf { it > 1 }
        val merchant = cleaned.replace(amountPattern, " ").replace(months, " ")
            .replace(brandPattern, " ").replace(accountNumber, " ").replace(dateTime, " ")
            .replace(noise, " ").replace(spaces, " ").trim(' ', '.', ',', '-', '+')
            .ifBlank { if (type == TransactionType.INCOME) "입금" else "결제" }
        return ParsedPaymentNotification(amount, type, merchant, hint, installment, if (known == null) 75 else 95)
    }

    private fun String.normalized() = lowercase().replace(spaces, "")

    fun matchAccountId(hint: String?, accounts: List<AccountEntity>): Long? {
        val key = hint?.normalized()?.takeIf { it.length >= 2 } ?: return null
        val names = brands.filter { it.value.normalized() == key }.map { it.key.normalized() } + key
        val active = accounts.filterNot { it.isArchived }
        val exact = active.filter { it.name.normalized() in names }
        if (exact.isNotEmpty()) return exact.singleOrNull()?.id
        return active.singleOrNull { account ->
            val name = account.name.normalized()
            names.any { name.contains(it) || (name.length >= 2 && it.startsWith(name)) }
        }?.id
    }

    private val rules = listOf(
        "food" to ("배달의민족|배민|요기요|쿠팡이츠|식당|음식점" to "식비|외식"),
        "cafe" to ("스타벅스|투썸|메가커피|메가mgc|카페|커피" to "카페|간식"),
        "mart" to ("gs25|cu|세븐일레븐|이마트|쿠팡|편의점|마트" to "마트|편의점"),
        "transport" to ("카카오t|카카오택시|택시|버스|지하철|주유소" to "교통|차량"),
        "salary" to ("급여|월급" to "급여|월급"),
    )

    fun matchCategoryId(merchant: String, type: TransactionType, categories: List<CategoryEntity>): Long? {
        val active = categories.filter { !it.isArchived && it.type.name == type.name }
        val key = merchant.normalized()
        val (icon, rule) = rules.firstOrNull { (_, rule) -> rule.first.split('|').any(key::contains) }
            ?: return active.firstOrNull { it.name.normalized() == key }?.id
        return (active.firstOrNull { category -> rule.second.split('|').any(category.name::contains) }
            ?: active.firstOrNull { it.iconKey == icon })?.id
    }
}
