package com.mewwallet.app.service.parser

import com.mewwallet.app.domain.model.Bank
import com.mewwallet.app.domain.model.Money
import com.mewwallet.app.domain.model.ThaiDates
import com.mewwallet.app.domain.model.thaiDigitsToArabic
import java.time.LocalDate
import java.time.LocalTime

/** Everything here was printed on the slip. A null means "could not read it", never a guess. */
data class SlipData(
    val amountSatang: Long? = null,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val senderName: String? = null,
    val receiverName: String? = null,
    val fromBank: Bank? = null,
    val toBank: Bank? = null,
    val senderAccount: String? = null,
    val receiverAccount: String? = null,
    val referenceId: String? = null,
    val feeSatang: Long? = null,
    val qr: SlipQr? = null,
    val confidence: Int = 0,
)

/** Contents of the small QR on Thai transfer slips. Holding one does not prove that the slip is genuine. */
data class SlipQr(val bank: Bank?, val bankCode: String, val transactionRef: String)

object SlipQrParser {
    fun parse(payload: String): SlipQr? {
        val top = tlv(payload) ?: return null
        val crc = top["91"] ?: return null
        if (!crc.equals(crc16(payload.dropLast(4)), ignoreCase = true)) return null
        val inner = tlv(top["00"] ?: return null) ?: return null
        val code = inner["01"]?.takeIf { it.length == 3 } ?: return null
        val ref = inner["02"]?.takeIf { it.isNotBlank() } ?: return null
        return SlipQr(Bank.fromCode(code), code, ref)
    }

    fun tlv(s: String): Map<String, String>? {
        val out = linkedMapOf<String, String>()
        var i = 0
        while (i < s.length) {
            if (i + 4 > s.length) return null
            val len = s.substring(i + 2, i + 4).toIntOrNull() ?: return null
            if (len < 0 || i + 4 + len > s.length) return null
            out[s.substring(i, i + 2)] = s.substring(i + 4, i + 4 + len)
            i += 4 + len
        }
        return out.takeIf { it.isNotEmpty() }
    }

    /** CRC-16/CCITT-FALSE */
    fun crc16(s: String): String {
        var crc = 0xFFFF
        for (b in s.toByteArray(Charsets.UTF_8)) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1 }
            crc = crc and 0xFFFF
        }
        return "%04X".format(java.util.Locale.ROOT, crc)
    }
}

object SlipTextParser {
    private val number = Regex("(?<![\\d,.xX*-])(\\d{1,3}(?:,\\d{3})+|\\d+)\\s?\\.\\s?(\\d{2})(?![\\d,])")
    private val amountLabel = Regex("จำนวน(?:เงิน)?|ยอดเงิน|ยอดโอน|ยอดชำระ|amount|total", RegexOption.IGNORE_CASE)
    private val feeLabel = Regex("ค่าธรรมเนียม|fee", RegexOption.IGNORE_CASE)
    private val balanceLabel = Regex("คงเหลือ|balance", RegexOption.IGNORE_CASE)
    private val person = Regex("^(?:[^ก-๙A-Za-z]*)(?:(?:จาก|ไปยัง|ผู้โอน|ผู้รับ(?:เงิน)?|from|to)\\s*:?\\s*)?((?:นาย|นางสาว|นาง|น\\.\\s?ส\\.|ด\\.ช\\.|ด\\.ญ\\.|บจก\\.?|บมจ\\.?|บริษัท|หจก\\.?|ร้าน|Mr\\.?|Mrs\\.?|Ms\\.?|Miss)\\s*.{2,50})$", RegexOption.IGNORE_CASE)
    private val account = Regex("(?=[\\dxX*-]{0,18}[xX*])[\\dxX*][\\dxX*-]{4,18}[\\dxX*]")
    private val ref = Regex("(?:รหัสอ้างอิง|เลขที่อ้างอิง|เลขอ้างอิง|หมายเลขอ้างอิง|เลขที่รายการ|เลขที่ธุรกรรม|\\bref(?:erence)?\\.?(?:\\s*(?:no|id|code))?|transaction\\s*(?:id|no))\\.?\\s*[:：]?\\s*([A-Za-z0-9]{8,40})", RegexOption.IGNORE_CASE)

    /** Tesseract tends to put spaces between Thai letters; close them up but keep spaces next to Latin and digits. */
    fun normalise(ocr: String): List<String> = thaiDigitsToArabic(ocr).lines()
        .map { line ->
            val single = Regex("(?<=[ก-๙]) (?=[ก-๙])")
            // Only collapse when most Thai "words" are single letters; otherwise spaces separate first and last names.
            val words = line.split(' ').filter { w -> w.isNotEmpty() && w.all { it in 'ก'..'๙' } }
            val broken = words.size >= 3 && words.count { it.length <= 2 } * 2 > words.size
            (if (broken) line.replace(single, "") else line).replace(Regex("\\s+"), " ").trim()
        }.filter { it.isNotEmpty() }

    fun parse(ocr: String, qr: SlipQr? = null, today: LocalDate): SlipData {
        val lines = normalise(ocr)
        val text = lines.joinToString("\n")

        data class Amount(val value: Long, val line: Int, val label: String)
        val amounts = lines.flatMapIndexed { i, line ->
            number.findAll(line).mapNotNull { m ->
                val before = line.substring(0, m.range.first)
                val label = if (before.any { it.isLetter() } || i == 0) before else lines[i - 1].takeUnless { number.containsMatchIn(it) }.orEmpty() + before
                Money.parse("${m.groupValues[1]}.${m.groupValues[2]}")?.let { Amount(it, i, label) }
            }.toList()
        }
        val fee = amounts.firstOrNull { feeLabel.containsMatchIn(it.label) }
        val candidates = amounts.filter { !feeLabel.containsMatchIn(it.label) && !balanceLabel.containsMatchIn(it.label) && it.value > 0 }
        val labelled = candidates.filter { amountLabel.containsMatchIn(it.label) }.map { it.value }.distinct()
        // Without a label, accept the figure only when it is the single candidate.
        val amount = labelled.singleOrNull() ?: candidates.map { it.value }.distinct().singleOrNull()

        val peopleAt = lines.mapIndexedNotNull { i, l -> person.find(l)?.groupValues?.get(1)?.trim()?.let { i to it } }
        val people = peopleAt.map { it.second }
        val accountsAt = lines.flatMapIndexed { i, l -> account.findAll(l).map { i to it.value }.toList() }.filter { (_, a) -> a.count(Char::isDigit) >= 3 }
        val accounts = accountsAt.map { it.second }
        val banksAt = lines.mapIndexedNotNull { i, l -> if (ref.containsMatchIn(l)) null else Bank.findIn(l)?.let { i to it } }
        val banks = banksAt.map { it.second }.fold(emptyList<Bank>()) { acc, b -> if (acc.lastOrNull() == b && acc.size != 1) acc else acc + b }
        val secondSide = peopleAt.getOrNull(1)?.first
        val firstAccount = accountsAt.getOrNull(0)?.first
        val from: Bank?; val to: Bank?
        when {
            qr?.bank != null -> { from = qr.bank; to = banks.dropWhile { it == qr.bank }.ifEmpty { banks.drop(1) }.firstOrNull() }
            banks.size >= 2 -> { from = banks[0]; to = banks[1] }
            // A single bank name is only used when its position clearly ties it to one side.
            else -> {
                val at = banksAt.firstOrNull()?.first
                from = banks.firstOrNull()?.takeIf { at != null && secondSide != null && at < secondSide && firstAccount != null && at <= firstAccount }
                to = banks.firstOrNull()?.takeIf { at != null && secondSide != null && at > secondSide }
            }
        }

        val date = ThaiDates.findDate(text, today)?.takeIf { it <= today.plusDays(1) }
        val time = ThaiDates.findTime(text)
        val printedRef = ref.find(text)?.groupValues?.get(1)
        var score = 0
        if (amount != null) score += if (labelled.size == 1) 40 else 25
        if (date != null) score += 15
        if (time != null) score += 10
        if (qr != null) score += 15 else if (printedRef != null) score += 8
        if (people.size >= 2) score += 10
        if (accounts.isNotEmpty()) score += 10
        return SlipData(
            amountSatang = amount, date = date, time = time,
            // One name alone could be either side, so it is only used when both were found.
            senderName = people.getOrNull(0).takeIf { people.size >= 2 }, receiverName = people.getOrNull(1),
            fromBank = from, toBank = to,
            senderAccount = accounts.getOrNull(0).takeIf { accounts.size >= 2 }, receiverAccount = accounts.getOrNull(1),
            referenceId = qr?.transactionRef ?: printedRef, feeSatang = fee?.value, qr = qr, confidence = score,
        )
    }
}
