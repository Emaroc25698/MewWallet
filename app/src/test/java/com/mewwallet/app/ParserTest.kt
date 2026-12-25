package com.mewwallet.app

import com.mewwallet.app.domain.model.*
import com.mewwallet.app.service.ocr.GrayImage
import com.mewwallet.app.service.parser.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** All texts here are invented. They prove the rules work, not that they match any bank's real wording. */
class ParserTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val posted = today.atTime(10, 30).toMillis()
    private fun note(text: String, title: String = "") = RawNotification("test.bank", title, text, postedAt = posted, key = "k")
    private fun parse(text: String) = KPlusParser().parse(note(text))

    @Test fun moneyParsing() {
        assertEquals(150000L, Money.parse("1,500.00")); assertEquals(35000L, Money.parse("฿350")); assertEquals(5L, Money.parse("0.05"))
        assertEquals(12350L, Money.parse("๑๒๓.๕ บาท")); assertEquals(-100L, Money.parse("-1"))
        for (bad in listOf("", "abc", "1.234", "1,50.00", "12,34", "1.2.3", "999999999999999999")) assertNull(bad, Money.parse(bad))
        assertEquals("1,234,567.89", Money.format(123456789)); assertEquals("-฿0.05", Money.formatBaht(-5)); assertEquals("1500.00", Money.plain(150000))
        for (v in longArrayOf(0, 1, 99, 100, 12345678901)) assertEquals(v, Money.parse(Money.format(v)))
    }

    @Test fun thaiDates() {
        val d = LocalDate.of(2025, 3, 5)
        for (s in listOf("5 มี.ค. 2568", "5 มีนาคม พ.ศ. 2568".replace("พ.ศ. ", ""), "05/03/2568", "5 มี.ค. 68", "05 Mar 2025", "2025-03-05", "๕ มีนาคม ๒๕๖๘", "5 มี . ค . 68", "05-03-25"))
            assertEquals(s, d, ThaiDates.findDate(s, today))
        assertNull(ThaiDates.findDate("31/02/2568", today)); assertNull(ThaiDates.findDate("ไม่มีวันที่", today))
        assertEquals(LocalDate.of(2024, 2, 29), ThaiDates.findDate("29 ก.พ. 2567", today))
        assertEquals(LocalTime.of(14, 5), ThaiDates.findTime("เวลา 14:05 น.")); assertEquals(LocalTime.of(14, 5), ThaiDates.findTime("2:05 PM"))
        assertEquals(LocalTime.of(9, 30, 15), ThaiDates.findTime("09:30:15")); assertNull(ThaiDates.findTime("1,500.00 บาท"))
    }

    @Test fun incomeFromTheSpec() {
        val p = parse("เงินเข้าบัญชี xxx1234 จำนวน 1,500.00 บาท")!!
        assertEquals(TxType.INCOME, p.type); assertEquals(150000L, p.amountSatang); assertEquals("1234", p.accountHint); assertEquals(100, p.confidence)
        assertEquals(posted, p.time)
    }

    @Test fun expenseFromTheSpec() {
        val p = parse("โอนเงินออก 350.00 บาท จากบัญชี xxx1234")!!
        assertEquals(TxType.EXPENSE, p.type); assertEquals(35000L, p.amountSatang); assertEquals("1234", p.accountHint); assertNull(p.senderName)
    }

    @Test fun balanceFeeTimeAndReference() {
        val p = parse("เงินออก 500.00 บาท บัญชี x-1234 ค่าธรรมเนียม 10.00 บาท ยอดเงินคงเหลือ 9,490.00 บาท 24/12/69 18:45 เลขอ้างอิง ABC1234567")!!
        assertEquals(50000L, p.amountSatang); assertEquals(949000L, p.balanceSatang); assertEquals("ABC1234567", p.referenceId)
        assertEquals(LocalDate.of(2026, 12, 24).atTime(18, 45).toMillis(), p.time)
    }

    @Test fun englishText() {
        val p = parse("You received THB 2,000.00 from Somchai to account xx5678")!!
        assertEquals(TxType.INCOME, p.type); assertEquals(200000L, p.amountSatang); assertEquals("5678", p.accountHint)
    }

    @Test fun secretsAndNonMovementsAreIgnored() {
        for (s in listOf("OTP 123456 ยอด 500.00 บาท", "รหัส OTP คือ 1234 สำหรับโอนเงินออก 500 บาท", "โอนเงินออก 500 บาท ไม่สำเร็จ", "โปรโมชั่น รับเงินคืน 100 บาท",
            "ครบกำหนดชำระ 1,200 บาท", "สวัสดีปีใหม่", "")) assertNull(s, parse(s))
    }

    @Test fun ambiguousTextGetsLowConfidence() {
        val both = parse("รับโอน 100.00 บาท และ ชำระ 200.00 บาท")!!
        assertNull(both.type); assertTrue(both.confidence < 60)
        assertNull(parse("รายการ 100.00 บาท")!!.type)
    }

    @Test fun maskHidesDigitsAndNames() {
        val m = SensitiveFilter.mask("เงินเข้า 1,500.00 บาท จาก นายสมชาย ใจดี บัญชี xxx1234")
        assertFalse(m, m.contains("สมชาย") || m.contains("1") || m.contains("ใจดี"))
    }

    @Test fun everyTargetBankHasAParserAndNoneClaimsToBeTested() {
        assertEquals(Bank.entries.toSet(), ParserRegistry.all.map { it.bank }.toSet()); assertTrue(ParserRegistry.all.none { it.support == ParserSupport.TESTED })
    }

    private fun qr(code: String, ref: String): String {
        fun f(t: String, v: String) = t + "%02d".format(v.length) + v
        val body = f("00", f("00", "000001") + f("01", code) + f("02", ref)) + f("51", "TH") + "9104"
        return body + SlipQrParser.crc16(body)
    }

    @Test fun slipQr() {
        assertEquals("29B1", SlipQrParser.crc16("123456789"))
        val s = qr("004", "0123456789ABCDEFGHIJ")
        assertEquals(SlipQr(Bank.KBANK, "004", "0123456789ABCDEFGHIJ"), SlipQrParser.parse(s))
        assertNull(SlipQrParser.parse(s.dropLast(1) + (if (s.last() == '0') '1' else '0'))); assertNull(SlipQrParser.parse("https://example.com")); assertNull(SlipQrParser.parse(""))
    }

    private val slip = """
        โอนเงินสำเร็จ
        24 ธ.ค. 2569 18:45 น.
        นาย ทดสอบ หนึ่ง
        ธนาคารกสิกรไทย
        xxx-x-x1234-x
        น.ส. ตัวอย่าง สอง
        ธนาคารไทยพาณิชย์
        xxx-x-x5678-x
        เลขที่รายการ: 012345678901ABC
        จำนวน:
        1,250.50 บาท
        ค่าธรรมเนียม:
        0.00 บาท
    """.trimIndent()

    @Test fun slipText() {
        val d = SlipTextParser.parse(slip, null, today)
        assertEquals(125050L, d.amountSatang); assertEquals(LocalDate.of(2026, 12, 24), d.date); assertEquals(LocalTime.of(18, 45), d.time)
        assertEquals(Bank.KBANK, d.fromBank); assertEquals(Bank.SCB, d.toBank); assertEquals("xxx-x-x1234-x", d.senderAccount); assertEquals("xxx-x-x5678-x", d.receiverAccount)
        assertEquals("นาย ทดสอบ หนึ่ง", d.senderName); assertEquals("น.ส. ตัวอย่าง สอง", d.receiverName)
        assertEquals("012345678901ABC", d.referenceId); assertEquals(0L, d.feeSatang)
    }

    @Test fun slipMissingFactsStayEmpty() {
        val blank = SlipTextParser.parse("ภาพไม่ชัด ~~~ ๆๆ", null, today)
        assertNull(blank.amountSatang); assertNull(blank.date); assertNull(blank.senderName); assertEquals(0, blank.confidence)
        assertNull("two unlabelled figures", SlipTextParser.parse("100.00\n250.00", null, today).amountSatang)
        assertNull("one name could be either side", SlipTextParser.parse("นาย ทดสอบ หนึ่ง\nจำนวน 10.00", null, today).senderName)
    }

    @Test fun ocrSpacesBetweenThaiLetters() {
        assertEquals("จำนวนเงิน 99.00 บาท", SlipTextParser.normalise("จ ำ น ว น เ ง ิ น 99.00 บาท").single())
    }

    @Test fun sameBankTransferKeepsBothBanks() {
        val d = SlipTextParser.parse("ธนาคารกสิกรไทย\nxxx-x-x1111-x\nธนาคารกสิกรไทย\nxxx-x-x2222-x\nจำนวนเงิน 20.00", null, today)
        assertEquals(Bank.KBANK, d.fromBank); assertEquals(Bank.KBANK, d.toBank)
    }

    /** Text as Tesseract really returned it for an invented English slip. */
    @Test fun englishSlipFromRealOcr() {
        val d = SlipTextParser.parse("Transfer Completed\n05 Mar 2026 - 09:07\nFrom\nMR. TEST ONE\nXXX-XXX123-4\nTo\nMS. SAMPLE TWO\nBangkok Bank\nXXX-X-X9876-xX\nAmount    89.00 THB\nFee   0.00 THB\nRef. No. 2026030509071234567", null, today)
        assertEquals(8900L, d.amountSatang); assertNull("the only bank belongs to the receiver", d.fromBank); assertEquals(Bank.BBL, d.toBank)
        assertEquals("2026030509071234567", d.referenceId); assertEquals("MR. TEST ONE", d.senderName); assertEquals("MS. SAMPLE TWO", d.receiverName); assertEquals(0L, d.feeSatang)
    }

    @Test fun headingBankIsTheSenderAndNotTheReceiver() {
        val d = SlipTextParser.parse("Krungthai กรุงไทย\nโอนเงินสำเร็จ\n24 ธ,ค, 69 - 18:45\nนาย ทดสอบ หนึ่ง\nกรุงไทย\nXXX-X-XX123-4\nน.ส. ตัวอย่าง สอง\nกสิกรไทย\nXXX-X-XX567-8\nจำนวนเงิน 50.00 บาท", null, today)
        assertEquals(Bank.KTB, d.issuer); assertEquals(Bank.KTB, d.fromBank); assertEquals(Bank.KBANK, d.toBank); assertEquals(LocalDate.of(2026, 12, 24), d.date)
        val logo = SlipTextParser.parse("SCB\nโอนเงินสำเร็จ\nนาย ทดสอบ หนึ่ง\nxxx-xxx123-4\nน.ส. ตัวอย่าง สอง\nxxx-xxx567-8\nจำนวนเงิน 50.00", null, today)
        assertEquals(Bank.SCB, logo.issuer); assertEquals(Bank.SCB, logo.fromBank); assertNull("receiver's logo has no text", logo.toBank)
        val q = SlipTextParser.parse("โอนเงินสำเร็จ\nนาย ทดสอบ หนึ่ง\nxxx-x-x1234-x\nน.ส. ตัวอย่าง สอง\nธ.ก.ส.\nxxx-x-x5678-x\nจำนวนเงิน 50.00", SlipQr(Bank.SCB, "014", "2026122412345678901"), today)
        assertEquals(Bank.SCB, q.issuer); assertEquals(Bank.BAAC, q.toBank); assertEquals(LocalDate.of(2026, 12, 24), q.date); assertTrue(q.dateFromReference)
        assertNull(SlipTextParser.parse("สวัสดี\nจำนวนเงิน 50.00", null, today).issuer)
    }

    @Test fun datesFromReferencesAndMisreadMonths() {
        assertEquals(LocalDate.of(2026, 12, 24), ThaiDates.findDate("24 ธันวาดม 2569", today)); assertNull("unclear short month is not guessed", ThaiDates.findDate("24 น.ค. 2569", today))
        assertNull(ThaiDates.fromReference("016358184502ABC01234", today)); assertNull(ThaiDates.fromReference("2027010112345678", today)); assertNull(ThaiDates.fromReference("2026133012345678", today))
    }

    /** Text as Tesseract really returned it for an invented slip with small grey print. */
    @Test fun repairsMisreadAccountMasksAndLabels() {
        val d = SlipTextParser.parse("SCB\nโอนเงินส\u0E4D\u0E32เร็จ\n24 ธ.ค. 2569 - 18:45\nรหัสอฮ้างอิง: 202612240aBcDeFgHiJkLmN\nจาก     นาย ทดสอบ หนึ่ง\n2%%0<-%%<123-4\nไปยัง     น.ส. ตัวอย่าง สอง\n%-5678\nจ\u0E4D\u0E32นวนเงิน    2,000.00\nส่วนลด 5.00", null, today)
        assertEquals(200000L, d.amountSatang); assertEquals("202612240aBcDeFgHiJkLmN", d.referenceId); assertEquals("x-5678", d.receiverAccount); assertTrue(d.senderAccount!!.endsWith("123-4")); assertEquals(Bank.SCB, d.issuer)
    }

    private fun memo(s: String) = SlipTextParser.parse(s, null, today)
    @Test fun readsMemo() {
        val a = memo("โอนเงินสำเร็จ\nจำนวนเงิน 80.00 บาท\nบันทึกช่วยจำ: ค่าข้าว"); assertEquals("ค่าข้าว", a.memo); assertEquals(8000L, a.amountSatang)
        val b = memo("จำนวนเงิน 80.00\nบันทึกช่วยจำ\nค่าห้อง 3,500.00 กรุงไทย 1/11/2569\nค่าธรรมเนียม 0.00"); assertEquals("ค่าห้อง 3,500.00 กรุงไทย 1/11/2569", b.memo); assertEquals(8000L, b.amountSatang); assertNull(b.issuer); assertNull(b.date); assertEquals(0L, b.feeSatang)
        assertNull(memo("บันทึกช่วยจำ:\nจำนวนเงิน 80.00").memo); assertEquals(8000L, memo("บันทึกช่วยจำ:\nจำนวนเงิน 80.00").amountSatang)
        // As Tesseract really returned "ค่าน้ำมัน" twice.
        for (x in listOf("ค่านำเมัน", "ค่าน\u0E49\u0E49\u0E32เมัน", "ค่าน\u0E4D\u0E49\u0E32มัน")) assertEquals("ค่าน้ำมัน", memo("บันทึกช่วยจำ: $x").memo)
        for (x in listOf("ค่านำ", "ค่าน้า")) assertEquals("ค่าน้ำ", memo("บันทึกช่วยจำ: $x").memo)
        assertEquals("ค่านายหน้า", memo("บันทึกช่วยจำ: ค่านายหน้า").memo)
        assertNull(memo("บันทึกสลิปแล้ว\nจำนวนเงิน 80.00").memo); assertEquals("dinner", memo("Memo : dinner\nAmount 5.00").memo)
    }

    @Test fun onlyBankAppsAreRecognised() {
        for ((n, x) in listOf("Bangkok Bank" to Bank.BBL, "K PLUS" to Bank.KBANK, "TrueMoney" to Bank.TRUEMONEY, "SCB EASY" to Bank.SCB, "Krungthai NEXT" to Bank.KTB, "เป๋าตัง" to Bank.KTB, "krungsri" to Bank.BAY, "ttb touch" to Bank.TTB, "MyMo" to Bank.GSB,
            "GHB ALL GEN" to Bank.GHB, "CIMB THAI" to Bank.CIMBT, "MAKE by KBank" to Bank.KBANK, "UOB TMRW" to Bank.UOB)) assertEquals(n, x, Bank.fromAppName(n))
        for (n in listOf("7-Eleven", "Authenticator", "Auto Clicker", "Bixby", "Browser", "Canva", "CapCut", "Central", "ChatGPT", "Chrome", "LINE", "Google", "Facebook", "Disney+", "TikTok", "Shopee", "MewWallet")) assertNull(n, Bank.fromAppName(n))
    }

    @Test fun secondLookOnlyFillsBlanks() {
        val a = SlipData(amountSatang = 100, confidence = 40); val b = SlipData(amountSatang = 999, date = today, issuer = Bank.SCB, confidence = 30)
        val r = SlipTextParser.fillBlanks(a, b); assertEquals(100L, r.amountSatang); assertEquals(today, r.date); assertEquals(Bank.SCB, r.issuer); assertEquals(Bank.SCB, r.fromBank)
    }

    @Test fun imageCleanup() {
        val w = 200; val h = 200
        val img = GrayImage(w, h, ByteArray(w * h) { val x = it % w; val y = it / w; (if (x in 60..140 && y in 60..140 && (x / 4 + y / 4) % 2 == 0) 120 else 150).toByte() })
        val c = img.crop(); assertTrue(c.width < w && c.height < h)
        val s = c.stretchContrast(); val vals = s.px.map { it.toInt() and 0xFF }
        assertEquals(0, vals.min()); assertEquals(255, vals.max())
        val flat = GrayImage(60, 60, ByteArray(3600) { 50 }); assertEquals(3600, flat.stretchContrast().px.size)
        val speck = ByteArray(3600) { 200.toByte() }.also { it[30 * 60 + 30] = 0 }; assertEquals(200, GrayImage(60, 60, speck).denoise()[30, 30])
    }

    @Test fun statementCsvWithPreamble() {
        val rows = com.mewwallet.app.backup.Csv.read("ธนาคารทดสอบ,,,,\nวันที่,เวลา,รายละเอียด,ถอนเงิน,ฝากเงิน,ยอดคงเหลือ\n,,ยอดยกมา,,,\"1,000.00\"\n01/12/2569,08:15,\"กาแฟ, เค้ก\",120.00,,880.00\n02/12/2569,,เงินเดือน,,\"20,000.00\",\"20,880.00\"\nxx,,เสีย,5.00,,1.00".toByteArray())
        val (h, m) = StatementParser.guess(rows)
        assertEquals(1, h); assertEquals(3, m[Field.MONEY_OUT]); assertEquals(4, m[Field.MONEY_IN]); assertEquals(5, m[Field.BALANCE])
        val r = StatementParser.read(rows, h, m, today)
        assertEquals(2, r.rows.size); assertEquals(listOf(6), r.unreadable)
        assertEquals(TxType.EXPENSE, r.rows[0].type); assertEquals(12000L, r.rows[0].amountSatang); assertEquals("กาแฟ, เค้ก", r.rows[0].description); assertTrue(r.rows[0].hasTime)
        assertEquals(2000000L, r.rows[1].amountSatang); assertFalse(r.rows[1].hasTime)
    }

    @Test fun statementPdfUsesBalanceMovement() {
        val r = StatementParser.readPdfText("ยอดยกมา 1,000.00\n01/12/69 08:15 กาแฟ 120.00 880.00\n02/12/69 เงินเข้า 500.00 1,380.00\n03/12/69 เพี้ยน 10.00 99.00\nหน้า 1", today)
        assertEquals(listOf(TxType.EXPENSE, TxType.INCOME), r.rows.map { it.type }); assertEquals(listOf(4), r.unreadable); assertEquals("กาแฟ", r.rows[0].description)
    }
}
