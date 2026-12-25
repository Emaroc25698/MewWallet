package com.mewwallet.app.service.parser

import com.mewwallet.app.domain.model.Bank
import com.mewwallet.app.domain.model.Money
import com.mewwallet.app.domain.model.ParserSupport
import com.mewwallet.app.domain.model.ThaiDates
import com.mewwallet.app.domain.model.TxType
import com.mewwallet.app.domain.model.thaiDigitsToArabic
import com.mewwallet.app.domain.model.toBangkok
import com.mewwallet.app.domain.model.toMillis

data class RawNotification(
    val packageName: String,
    val title: String,
    val text: String,
    val bigText: String = "",
    val postedAt: Long,
    val key: String = "",
) {
    /** bigText usually repeats text; keep each distinct line once. */
    val body: String get() = listOf(title, text, bigText).flatMap { it.lines() }.map { it.trim() }
        .filter { it.isNotEmpty() }.distinct().joinToString("\n")
}

data class ParsedBankEvent(
    val bank: Bank,
    val type: TxType?,
    val amountSatang: Long,
    val time: Long,
    val accountHint: String? = null,
    val balanceSatang: Long? = null,
    val senderName: String? = null,
    val receiverName: String? = null,
    val referenceId: String? = null,
    val confidence: Int,
)

interface BankNotificationParser {
    val bank: Bank
    val support: ParserSupport
    /** Null when the text is not a money movement or cannot be read safely. */
    fun parse(n: RawNotification): ParsedBankEvent?
}

/** Anything that smells like a login secret is dropped before parsing and is never stored. */
object SensitiveFilter {
    private val secret = Regex(
        "\\bOTP\\b|one[- ]?time|passcode|password|\\bPIN\\b|รหัสผ่าน|รหัส\\s*OTP|รหัสยืนยัน|รหัสลับ|verification code|เข้าสู่ระบบ|log ?in|sign ?in",
        RegexOption.IGNORE_CASE,
    )
    fun isSensitive(text: String) = secret.containsMatchIn(text)

    /** For opt-in samples: digits become 0 and any name after a person/transfer marker is hidden. */
    fun mask(text: String): String = thaiDigitsToArabic(text)
        .replace(Regex("(นาย|นางสาว|นาง|น\\.ส\\.|Mr\\.?|Mrs\\.?|Ms\\.?|Miss)\\s*\\S+(\\s+\\S+)?", RegexOption.IGNORE_CASE), "<NAME>")
        .replace(Regex("(จาก|ไปยัง|ไปที่|\\bfrom\\b|\\bto\\b)(\\s*)(?!บัญชี|บ/ช|<NAME>|[xX*\\d])[^\\s\\d]+", RegexOption.IGNORE_CASE), "$1$2<NAME>")
        .replace(Regex("\\d"), "0")
}

/**
 * Bank-neutral reader. It relies on wording that is generic Thai/English for money in and out,
 * not on any claim about a bank's real format. Ambiguity lowers confidence instead of being guessed away.
 */
open class GenericBankParser(
    override val bank: Bank,
    override val support: ParserSupport = ParserSupport.NEEDS_SAMPLES,
    private val extraIncome: List<String> = emptyList(),
    private val extraExpense: List<String> = emptyList(),
) : BankNotificationParser {

    override fun parse(n: RawNotification): ParsedBankEvent? {
        val body = thaiDigitsToArabic(n.body)
        if (SensitiveFilter.isSensitive(body) || notMovement.containsMatchIn(body)) return null

        val amounts = amountRegex.findAll(body).mapNotNull { m ->
            val raw = m.groupValues[1].ifEmpty { m.groupValues[2] }
            Money.parse(raw)?.takeIf { it > 0 }?.let { it to body.substring(maxOf(0, m.range.first - 22), m.range.first).substringAfterLast('\n') }
        }.toList()
        val balance = amounts.firstOrNull { balanceWord.containsMatchIn(it.second) }?.first
        val main = amounts.filterNot { balanceWord.containsMatchIn(it.second) || feeWord.containsMatchIn(it.second) }.map { it.first }.distinct()
        if (main.isEmpty()) return null

        val income = (incomeWords + extraIncome).any { body.contains(it, true) }
        val expense = (expenseWords + extraExpense).any { body.contains(it, true) }
        val type = when {
            income && !expense -> TxType.INCOME
            expense && !income -> TxType.EXPENSE
            else -> null
        }

        val hint = accountRegex.find(body)?.groupValues?.get(1)?.filter(Char::isDigit)?.takeLast(4)?.takeIf { it.length >= 3 }
        val posted = n.postedAt.toBangkok()
        val date = ThaiDates.findDate(body, posted.toLocalDate())
        val time = ThaiDates.findTime(body)
        // A printed time without a date belongs to the day the notification arrived.
        val at = if (time != null) (date ?: posted.toLocalDate()).atTime(time).toMillis() else n.postedAt
        val safeTime = if (at > n.postedAt + DAY || at < n.postedAt - 30 * DAY) n.postedAt else at

        var score = 40
        if (main.size == 1) score += 20
        if (type != null) score += 25
        if (hint != null) score += 15
        return ParsedBankEvent(
            bank = bank, type = type, amountSatang = main.first(), time = safeTime, accountHint = hint, balanceSatang = balance,
            senderName = if (type == TxType.INCOME) nameAfter(body, "จาก|from") else null,
            receiverName = if (type == TxType.EXPENSE) nameAfter(body, "ไปยัง|ไปที่|ให้กับ|ให้|to|ที่ร้าน|ที่|at") else null,
            referenceId = refRegex.find(body)?.groupValues?.get(1),
            confidence = score,
        )
    }

    private fun nameAfter(body: String, words: String): String? =
        Regex("(?:$words)\\s*((?:นาย|นางสาว|นาง|น\\.ส\\.|บจก\\.|บมจ\\.|ร้าน|[A-Za-zก-ฮเ-ไ])[^\\n\\d,:;()]{1,40})", RegexOption.IGNORE_CASE)
            .findAll(body).map { it.groupValues[1] }
            .map { it.split(Regex("\\s(?:จำนวน|วันที่|เมื่อ|เวลา|บัญชี|ยอด|on\\b|amount)"))[0].trim() }
            .firstOrNull { it.length >= 2 && !it.startsWith("บัญชี") && !it.startsWith("บ/ช") && !it.startsWith("account", true) }

    private companion object {
        const val DAY = 86_400_000L
        val amountRegex = Regex(
            "(?:฿|THB|(?:จำนวน(?:เงิน)?|ยอด(?:เงิน)?|amount)\\s*:?)\\s*((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d{1,2})?)(?![\\d,])" +
                "|(?<![\\d,.xX*-])((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d{1,2})?)\\s*(?:บาท|บ\\.|THB|baht)",
            RegexOption.IGNORE_CASE,
        )
        val balanceWord = Regex("คงเหลือ|ใช้ได้|balance|available|เหลือ", RegexOption.IGNORE_CASE)
        val feeWord = Regex("ค่าธรรมเนียม|fee", RegexOption.IGNORE_CASE)
        /** Requests, promotions and failures mention money but no money moved. */
        val notMovement = Regex(
            "ไม่สำเร็จ|ล้มเหลว|ถูกปฏิเสธ|ยกเลิกรายการ|failed|declined|unsuccessful|ครบกำหนดชำระ|แจ้งยอด|โปรโมชั่น|รับส่วนลด|สินเชื่อ|promotion|cashback up to|payment due|เรียกเก็บเงิน|request(?:ed)? money",
            RegexOption.IGNORE_CASE,
        )
        val incomeWords = listOf("เงินเข้า", "รับโอน", "โอนเข้า", "ฝากเงิน", "รับเงิน", "ได้รับเงิน", "เงินคืน", "received", "deposit", "money in", "credited")
        val expenseWords = listOf("เงินออก", "โอนออก", "โอนเงินออก", "ถอนเงิน", "หักบัญชี", "ชำระ", "จ่ายเงิน", "จ่ายบิล", "ใช้จ่าย", "เติมเงิน",
            "โอนเงินสำเร็จ", "โอนเงินให้", "โอนไป", "withdraw", "paid", "payment", "spent", "money out", "debited", "transferred to")
        val accountRegex = Regex("((?:[xX*]+[-\\dxX*]*\\d{3,}(?:-?[\\dxX*])*)|(?:(?:บัญชี|บ/ช|a/c|account)\\s*(?:เลขที่|no\\.?)?\\s*[-\\d]{4,}))", RegexOption.IGNORE_CASE)
        val refRegex = Regex("(?:เลขที่อ้างอิง|เลขอ้างอิง|รหัสอ้างอิง|หมายเลขอ้างอิง|เลขที่รายการ|\\bref(?:erence)?\\.?(?:\\s*(?:no|id))?)\\.?\\s*[:：]?\\s*([A-Za-z0-9]{6,40})", RegexOption.IGNORE_CASE)
    }
}

/*
 * One class per bank so a real, masked sample can be turned into a bank-specific rule (and a test) in one place.
 * No real wording is known yet, therefore every class says NEEDS_SAMPLES and adds nothing to the generic rules.
 */
class KPlusParser : GenericBankParser(Bank.KBANK)
class ScbParser : GenericBankParser(Bank.SCB)
class KrungthaiParser : GenericBankParser(Bank.KTB)
class BangkokBankParser : GenericBankParser(Bank.BBL)
class KrungsriParser : GenericBankParser(Bank.BAY)
class TtbParser : GenericBankParser(Bank.TTB)
class MyMoParser : GenericBankParser(Bank.GSB)
class GhbParser : GenericBankParser(Bank.GHB)
class CimbParser : GenericBankParser(Bank.CIMBT)
class TrueMoneyParser : GenericBankParser(Bank.TRUEMONEY)

object ParserRegistry {
    private val named: List<BankNotificationParser> = listOf(
        KPlusParser(), ScbParser(), KrungthaiParser(), BangkokBankParser(), KrungsriParser(), TtbParser(),
        MyMoParser(), GhbParser(), CimbParser(), TrueMoneyParser(), GenericBankParser(Bank.OTHER, ParserSupport.EXPERIMENTAL),
    )
    /** Banks without a class of their own use the generic rules. */
    val all: List<BankNotificationParser> = Bank.entries.map { b -> named.firstOrNull { it.bank == b } ?: GenericBankParser(b) }
    fun forBank(bank: Bank): BankNotificationParser = all.first { it.bank == bank }
}
