package com.mewwallet.app.backup

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.res.ResourcesCompat
import com.mewwallet.app.R
import com.mewwallet.app.data.entity.TransactionEntity
import com.mewwallet.app.data.repository.Wallet
import com.mewwallet.app.domain.model.*
import com.mewwallet.app.domain.usecase.Analytics
import com.mewwallet.app.domain.usecase.Ledger
import java.io.ByteArrayOutputStream
import java.time.LocalDate

/** Readable exports. They are not encrypted, and the UI says so before saving. */
class Exporter(private val context: Context, private val w: Wallet, private val from: LocalDate, private val toExclusive: LocalDate) {
    private val range = from.startMillis() until toExclusive.startMillis()
    private val rows = Ledger.counted(w.transactions).filter { it.transactionTime in range }.sortedBy { it.transactionTime }
    private val header = listOf("วันที่", "เวลา", "ประเภท", "หมวดหมู่", "บัญชี", "บัญชีปลายทาง", "ร้านค้า/ผู้รับ/ผู้โอน", "หมายเหตุ", "จำนวนเงิน (บาท)", "เลขอ้างอิง", "แหล่งที่มา")

    private fun signed(t: TransactionEntity) = if (t.type == TxType.EXPENSE) -t.amountSatang else t.amountSatang
    private fun type(t: TransactionEntity) = when (t.type) { TxType.INCOME -> "รายรับ"; TxType.EXPENSE -> "รายจ่าย"; else -> "โอนระหว่างบัญชี" }
    private fun cells(t: TransactionEntity): List<String> {
        val at = t.transactionTime.toBangkok()
        return listOf(at.toLocalDate().toString(), ThaiDates.formatTime(at.toLocalTime()), type(t), w.category(t.categoryId)?.name.orEmpty(), w.account(t.accountId)?.name.orEmpty(), w.account(t.destinationAccountId)?.name.orEmpty(),
            t.merchantName ?: t.receiverName ?: t.senderName ?: "", t.description.orEmpty(), Money.plain(signed(t)), t.referenceId.orEmpty(), t.source.name)
    }

    fun csv(): ByteArray = Csv.write(listOf(header) + rows.map(::cells))

    fun xlsx(): ByteArray {
        fun text(s: String): Xlsx.Cell = Xlsx.Cell.Text(s)
        fun number(v: Long): Xlsx.Cell = Xlsx.Cell.Number(Money.plain(v))
        val t = Ledger.totals(w.transactions, range)
        return Xlsx.write(listOf(
            "รายการ" to listOf(header.map { text(it) }) + rows.map { r -> cells(r).mapIndexed { i, c -> if (i == 8) number(signed(r)) else text(c) } },
            "สรุป" to listOf(listOf(text("สรุป"), text("บาท")), listOf(text("รายรับรวม"), number(t.income)), listOf(text("รายจ่ายรวม"), number(t.expense)), listOf(text("รายรับหักรายจ่าย"), number(t.net))) +
                Analytics.byCategory(w.transactions, range).map { listOf(text("รายจ่าย: " + (w.category(it.categoryId)?.name ?: "ยังไม่จัดหมวดหมู่")), number(it.amount)) },
        ))
    }

    fun pdf(): ByteArray {
        val doc = PdfDocument(); val W = 595; val Hh = 842; val m = 40f
        val regular = ResourcesCompat.getFont(context, R.font.noto_sans_thai_regular) ?: Typeface.DEFAULT
        val bold = ResourcesCompat.getFont(context, R.font.noto_sans_thai_bold) ?: Typeface.DEFAULT_BOLD
        fun paint(size: Float, color: Long, b: Boolean = false, right: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color.toInt(); typeface = if (b) bold else regular; textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val ink = 0xFF49343D; val soft = 0xFF7A646E; val green = 0xFF23774F; val rose = 0xFFB4465C
        var pageNo = 0; var page: PdfDocument.Page? = null; var c = Canvas(); var y = 0f
        fun newPage() { page?.let(doc::finishPage); pageNo++; val p = doc.startPage(PdfDocument.PageInfo.Builder(W, Hh, pageNo).create()); page = p; c = p.canvas; y = 54f; c.drawText("MewWallet · $pageNo", W - m, Hh - 24f, paint(8f, soft, right = true)) }
        fun fit(s: String, p: Paint, width: Float): String { if (p.measureText(s) <= width) return s; val n = p.breakText(s, true, width - p.measureText("…"), null); return s.take(n) + "…" }
        newPage()
        c.drawText("รายงานรายรับ–รายจ่าย", m, y, paint(20f, ink, true)); y += 20
        c.drawText("${ThaiDates.format(from)} – ${ThaiDates.format(toExclusive.minusDays(1))}", m, y, paint(11f, soft)); y += 26
        val t = Ledger.totals(w.transactions, range)
        listOf(Triple("รายรับรวม", t.income, green), Triple("รายจ่ายรวม", t.expense, rose), Triple("รายรับหักรายจ่าย", t.net, ink)).forEachIndexed { i, (l, v, col) ->
            val x = m + i * 172f; fill.color = 0xFFFFF0F5.toInt(); c.drawRoundRect(RectF(x, y, x + 162, y + 52), 10f, 10f, fill)
            c.drawText(l, x + 10, y + 18, paint(9f, soft)); c.drawText(Money.formatBaht(v), x + 10, y + 39, paint(14f, col, true))
        }
        y += 80
        val buckets = Analytics.buckets(w.transactions, from, toExclusive); val max = buckets.maxOfOrNull { maxOf(it.totals.income, it.totals.expense) } ?: 0
        if (max > 0) {
            c.drawText("รายรับ (เขียว ซ้าย) และรายจ่าย (ชมพู ขวา)", m, y, paint(11f, ink, true)); y += 12
            val h = 110f; val step = (W - 2 * m) / buckets.size
            buckets.forEachIndexed { i, b ->
                val x = m + i * step; val bw = (step * .36f).coerceAtMost(18f)
                fill.color = green.toInt(); c.drawRect(x + step / 2 - bw, y + h - h * b.totals.income / max, x + step / 2, y + h, fill)
                fill.color = rose.toInt(); c.drawRect(x + step / 2, y + h - h * b.totals.expense / max, x + step / 2 + bw, y + h, fill)
                if (buckets.size <= 12 || i % 5 == 0) c.drawText(if (buckets.size <= 31 && toExclusive.toEpochDay() - from.toEpochDay() <= 31) "${b.start.dayOfMonth}" else ThaiDates.shortMonth(b.start.monthValue), x + step / 2 - 6, y + h + 12, paint(8f, soft))
            }
            y += h + 36
        }
        val slices = Analytics.byCategory(w.transactions, range)
        if (slices.isNotEmpty()) {
            c.drawText("รายจ่ายตามหมวดหมู่", m, y, paint(11f, ink, true)); y += 18
            for (s in slices.take(12)) {
                val cat = w.category(s.categoryId); c.drawText(fit(cat?.name ?: "ยังไม่จัดหมวดหมู่", paint(10f, ink), 120f), m, y, paint(10f, ink))
                fill.color = cat?.color ?: 0xFFC9BCC3.toInt(); c.drawRoundRect(RectF(m + 130, y - 8, m + 130 + 240f * s.amount / slices[0].amount, y), 3f, 3f, fill)
                c.drawText("${Money.formatBaht(s.amount)}  (${s.percent}%)", W - m, y, paint(10f, ink, right = true)); y += 17
            }
        }
        y += 16; c.drawText("รายการทั้งหมด (${rows.size})", m, y, paint(11f, ink, true)); y += 18
        for (r in rows) {
            if (y > Hh - 50) newPage()
            val at = r.transactionTime.toBangkok(); val p = paint(9f, ink)
            c.drawText(ThaiDates.format(at.toLocalDate()) + " " + ThaiDates.formatTime(at.toLocalTime()), m, y, paint(9f, soft))
            c.drawText(fit(listOf(w.category(r.categoryId)?.name ?: type(r), r.merchantName ?: r.receiverName ?: r.senderName ?: r.description ?: "").filter { it.isNotBlank() }.joinToString(" · "), p, 230f), m + 105, y, p)
            c.drawText(fit(w.account(r.accountId)?.name.orEmpty(), p, 80f), m + 345, y, paint(9f, soft))
            c.drawText((if (r.type == TxType.INCOME) "+" else if (r.type == TxType.EXPENSE) "-" else "") + Money.format(r.amountSatang), W - m, y, paint(9f, if (r.type == TxType.INCOME) green else if (r.type == TxType.EXPENSE) rose else ink, right = true)); y += 15
        }
        page?.let(doc::finishPage)
        return ByteArrayOutputStream().also { doc.writeTo(it); doc.close() }.toByteArray()
    }
}
