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
    /** The bank whose app made this slip: from the slip QR first, then from the heading. */
    val issuer: Bank? = null,
    /** True when the printed date was unreadable and the day came from the reference number. */
    val dateFromReference: Boolean = false,
    /** What the sender typed in "บันทึกช่วยจำ". */
    val memo: String? = null,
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
    private val ref = Regex("(?:(?:รหัส|เลขที่|หมายเลข|เลข)\\s*อ.{0,3}างอิง|เลขที่รายการ|เลขที่ธุรกรรม|\\bref(?:erence)?\\.?(?:\\s*(?:no|id|code))?|transaction\\s*(?:id|no))\\.?\\s*[:：]?\\s*([A-Za-z0-9]{8,40})", RegexOption.IGNORE_CASE)

    /** Tesseract tends to put spaces between Thai letters; close them up but keep spaces next to Latin and digits. */
    fun normalise(ocr: String): List<String> = thaiDigitsToArabic(ocr).replace(Regex("\u0E4D([\u0E48-\u0E4B]?)\u0E32"), "$1\u0E33").replace(Regex("([\u0E48-\u0E4B])\u0E4D\u0E32"), "$1\u0E33").lines().map(::repairMask)
        .map { line ->
            val single = Regex("(?<=[ก-๙]) (?=[ก-๙])")
            // Only collapse when most Thai "words" are single letters; otherwise spaces separate first and last names.
            val words = line.split(' ').filter { w -> w.isNotEmpty() && w.all { it in 'ก'..'๙' } }
            val broken = words.size >= 3 && words.count { it.length <= 2 } * 2 > words.size
            (if (broken) line.replace(single, "") else line).replace(Regex("\\s+"), " ").trim()
        }.filter { it.isNotEmpty() }

    // OCR may drop or swap a mark or two in the label, so the vowels and tone marks are optional.
    private val memoLabel = Regex("^\\W*(?:บ[ัี้้]?น?ท[ึีิ]?ก\\s*ช[่้]?ว?ย\\s*จ[ำาํ]*|บันทึก(?=\\s*[:：]|\\s*$)|หมายเหตุ|โน[้่]?ต|memo|note)\\s*[:：.]?\\s*(.*)$", RegexOption.IGNORE_CASE)
    private val otherLabel = Regex("^\\W*(?:จำนวน|ยอด|ค่าธรรมเนียม|จาก\\b|ไปยัง|ผู้รับ|ผู้โอน|วันที่|เลขที่|เลขอ้างอิง|รหัส|หมายเลข|สแกน|ตรวจสอบ|amount|fee|from|to\\b|date|ref|transaction|scan)", RegexOption.IGNORE_CASE)

    /** Misreadings Tesseract really makes with "น้ำ": lost or doubled marks, and a stray "เ" inside "น้ำมัน". */
    private fun repairMemo(s: String): String = s.replace(Regex("([\u0E48-\u0E4B])\\1+\u0E32"), "$1\u0E33").replace(Regex("([\u0E48-\u0E4B])\\1+"), "$1").replace(Regex("น[้่]?ำเ?มัน"), "น้ำมัน").replace(Regex("ค่าน[้่]?[ำา](?![ก-๙])"), "ค่าน้ำ")

    /** Pulls the memo out first, so a note such as "ค่าห้อง 3,500.00" is never read as the amount, a date or a bank. */
    private fun takeMemo(lines: List<String>): Pair<String?, List<String>> {
        lines.forEachIndexed { i, line ->
            val rest = memoLabel.find(line)?.groupValues?.get(1)?.trim() ?: return@forEachIndexed
            val below = lines.getOrNull(i + 1)?.takeIf { !otherLabel.containsMatchIn(it) }
            val own = rest.any { it.isLetterOrDigit() }
            val value = (if (own) rest else below)?.trim(' ', ':', '-', '.', '"', '“', '”', '|')?.take(100)
            if (value != null && value.count { it.isLetterOrDigit() } >= 2) return repairMemo(value) to lines.filterIndexed { n, _ -> n != i && (own || n != i + 1) }
            return null to lines.filterIndexed { n, _ -> n != i }
        }
        return null to lines
    }

    /** Small "xxx-x-x1234-x" often comes back as "%%<-%-%1234-%". Only words shaped like a masked account are touched. */
    private fun repairMask(line: String): String = Regex("\\S*[%<>«*xX]\\S*").replace(line) { m ->
        val w = m.value
        if ('-' in w && w.count(Char::isDigit) >= 3 && w.all { it.isDigit() || it in "%<>«*xX-" }) w.replace(Regex("[%<>«]"), "x") else w
    }

    fun parse(ocr: String, qr: SlipQr? = null, today: LocalDate): SlipData {
        val (memo, lines) = takeMemo(normalise(ocr))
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
        val firstSide = listOfNotNull(peopleAt.getOrNull(0)?.first, accountsAt.getOrNull(0)?.first).minOrNull()
        val secondSide = peopleAt.getOrNull(1)?.first ?: accountsAt.getOrNull(1)?.first
        val body = banksAt.filter { firstSide == null || it.first >= firstSide }
        val heading = banksAt.filter { firstSide != null && it.first < firstSide }.map { it.second }
        // The app that makes a transfer slip is the sender's own bank.
        val issuer = qr?.bank ?: heading.firstOrNull()
        val from: Bank?; val to: Bank?
        when {
            body.size >= 2 -> { from = qr?.bank ?: body[0].second; to = body[1].second }
            body.size == 1 -> {
                val (at, bank) = body[0]
                // Without names, "bank, account, bank, account" puts the receiver's bank right after the first account.
                val receiver = secondSide != null && (at >= secondSide || (peopleAt.isEmpty() && firstSide != null && at > firstSide))
                val sender = secondSide != null && !receiver
                from = issuer ?: bank.takeIf { sender }
                // "Bank, name, account" layouts print the receiver's bank just above the receiver's name.
                to = bank.takeIf { receiver || (issuer != null && it != issuer) }
            }
            heading.size >= 2 -> { from = issuer; to = heading[1].takeIf { firstSide == null } }
            else -> { from = issuer; to = null }
        }

        val secondPerson = peopleAt.getOrNull(1)?.first
        val senderAccount = if (secondPerson != null) accountsAt.firstOrNull { it.first < secondPerson }?.second else accounts.getOrNull(0).takeIf { accounts.size >= 2 }
        val receiverAccount = if (secondPerson != null) accountsAt.firstOrNull { it.first >= secondPerson }?.second else accounts.getOrNull(1)

        val reference = qr?.transactionRef ?: ref.find(text)?.groupValues?.get(1)
        val printedDate = ThaiDates.findDate(text, today)?.takeIf { it <= today.plusDays(1) }
        val date = printedDate ?: ThaiDates.fromReference(reference, today)
        val time = ThaiDates.findTime(text)
        var score = 0
        if (amount != null) score += if (labelled.size == 1) 40 else 25
        if (printedDate != null) score += 15 else if (date != null) score += 8
        if (time != null) score += 10
        if (qr != null) score += 15 else if (reference != null) score += 8
        if (people.size >= 2) score += 10
        if (accounts.isNotEmpty()) score += 10
        return SlipData(
            amountSatang = amount, date = date, time = time,
            // One name alone could be either side, so it is only used when both were found.
            senderName = people.getOrNull(0).takeIf { people.size >= 2 }, receiverName = people.getOrNull(1),
            fromBank = from, toBank = to,
            senderAccount = senderAccount, receiverAccount = receiverAccount,
            referenceId = reference, issuer = issuer ?: from, memo = memo, dateFromReference = printedDate == null && date != null, feeSatang = fee?.value, qr = qr, confidence = score,
        )
    }

    /** Second look at the same picture: only fills blanks, never overrides what was read first. */
    fun fillBlanks(first: SlipData, second: SlipData): SlipData {
        val takeDate = first.date == null || (first.dateFromReference && second.date != null && !second.dateFromReference)
        val r = first.copy(
            amountSatang = first.amountSatang ?: second.amountSatang,
            date = if (takeDate) second.date else first.date,
            dateFromReference = if (takeDate) second.dateFromReference else first.dateFromReference,
            time = first.time ?: second.time, referenceId = first.referenceId ?: second.referenceId,
            memo = first.memo ?: second.memo,
            issuer = first.issuer ?: second.issuer, fromBank = first.fromBank ?: second.issuer,
        )
        fun gain(had: Any?, has: Any?, points: Int) = if (had == null && has != null) points else 0
        return r.copy(confidence = (first.confidence + gain(first.amountSatang, r.amountSatang, 25) + gain(first.date, r.date, 12) + gain(first.time, r.time, 8)).coerceAtMost(100))
    }
}
