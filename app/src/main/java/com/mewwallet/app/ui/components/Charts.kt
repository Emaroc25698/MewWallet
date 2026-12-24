package com.mewwallet.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mewwallet.app.data.repository.Wallet
import com.mewwallet.app.domain.model.Money
import com.mewwallet.app.domain.model.ThaiDates
import com.mewwallet.app.domain.usecase.Bucket
import com.mewwallet.app.domain.usecase.Slice
import com.mewwallet.app.ui.theme.Lang
import com.mewwallet.app.ui.theme.LocalExtra
import com.mewwallet.app.ui.theme.money
import com.mewwallet.app.ui.theme.t

@Composable
private fun grow(key: Any?): Float {
    val animate = LocalExtra.current.animate
    val a = remember(key) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(key) { a.animateTo(1f, tween(600)) }
    return a.value
}

@Composable
fun Dot(color: Color) = Box(Modifier.size(10.dp).background(color, CircleShape))

/** Up to five named slices; the rest is grouped so the ring stays readable. Amounts are always written next to it. */
@Composable
fun DonutWithLegend(slices: List<Slice>, w: Wallet, hide: Boolean, size: Dp = 132.dp) {
    val top = slices.take(5); val rest = slices.drop(5).sumOf { it.amount }; val total = slices.sumOf { it.amount }
    val grey = MaterialTheme.colorScheme.outline
    data class Part(val name: String, val amount: Long, val color: Color)
    val parts = top.map { s -> w.category(s.categoryId).let { Part(it?.label ?: t("ยังไม่จัดหมวดหมู่", "Uncategorised"), s.amount, Color(it?.color ?: 0xFFC9BCC3.toInt())) } } + (if (rest > 0) listOf(Part(t("ที่เหลือ", "The rest"), rest, grey)) else emptyList())
    val g = grow(slices)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(size).semantics { contentDescription = t("กราฟสัดส่วนรายจ่ายตามหมวดหมู่", "Spending share by category") }) {
                val stroke = 20.dp.toPx(); val box = Size(this.size.width - stroke, this.size.height - stroke); var a = -90f
                val gap = if (parts.size > 1) 2.5f else 0f
                parts.forEach { p -> val sweep = 360f * p.amount / total; drawArc(p.color, a + gap / 2, ((sweep - gap) * g).coerceAtLeast(.5f), false, Offset(stroke / 2, stroke / 2), box, style = Stroke(stroke)); a += sweep }
            }
            Text(if (hide) "••••" else "฿" + Money.format(total).substringBefore('.'), style = MaterialTheme.typography.titleSmall.money)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            parts.forEach { p -> Row(verticalAlignment = Alignment.CenterVertically) { Dot(p.color); Text(p.name, Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.bodySmall, maxLines = 1); Text("${(p.amount * 100 + total / 2) / total}%", style = MaterialTheme.typography.labelMedium.money) } }
        }
    }
}

private fun bucketLabel(b: Bucket, monthly: Boolean) = if (monthly) ThaiDates.shortMonth(b.start.monthValue, !Lang.english) else b.start.dayOfMonth.toString()

@Composable
fun IncomeExpenseBars(b: List<Bucket>, monthly: Boolean, hide: Boolean, height: Dp = 150.dp) {
    val e = LocalExtra.current; val line = MaterialTheme.colorScheme.outlineVariant; val g = grow(b)
    val max = b.maxOfOrNull { maxOf(it.totals.income, it.totals.expense) }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(e.income); Text(t("รายรับ", "Income"), style = MaterialTheme.typography.bodySmall); Dot(e.expense); Text(t("รายจ่าย", "Expense"), style = MaterialTheme.typography.bodySmall)
            Text(if (hide) "" else t("สูงสุด ", "max ") + "฿" + Money.format(max).substringBefore('.'), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        Canvas(Modifier.fillMaxWidth().height(height).semantics { contentDescription = t("กราฟแท่งรายรับและรายจ่าย", "Income and expense bars") }) {
            for (i in 0..2) drawLine(line, Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1.dp.toPx())
            val step = size.width / b.size; val bw = (step * .36f).coerceAtMost(14.dp.toPx()); val r = CornerRadius(bw / 3)
            b.forEachIndexed { i, x ->
                val mid = step * i + step / 2; val hi = size.height * x.totals.income / max * g; val he = size.height * x.totals.expense / max * g
                if (hi > 0) drawRoundRect(e.income, Offset(mid - bw - 1, size.height - hi), Size(bw, hi), r)
                if (he > 0) drawRoundRect(e.expense, Offset(mid + 1, size.height - he), Size(bw, he), r)
            }
        }
        AxisLabels(b.map { bucketLabel(it, monthly) })
    }
}

@Composable
private fun AxisLabels(labels: List<String>) {
    if (labels.isEmpty()) return
    val pick = if (labels.size <= 7) labels.indices.toList() else (0..4).map { it * (labels.size - 1) / 4 }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (labels.size <= 7) Arrangement.SpaceAround else Arrangement.SpaceBetween) { pick.forEach { Text(labels[it], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
}

/** One running line, for spending or savings over time. May go below zero. */
@Composable
fun LineChart(values: List<Long>, labels: List<String>, color: Color, description: String, height: Dp = 130.dp) {
    val line = MaterialTheme.colorScheme.outlineVariant; val g = grow(values)
    val max = maxOf(values.maxOrNull() ?: 0, 0); val min = minOf(values.minOrNull() ?: 0, 0); val span = (max - min).coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
            fun y(v: Long) = size.height - size.height * ((v - min).toFloat() / span)
            drawLine(line, Offset(0f, y(0)), Offset(size.width, y(0)), 1.dp.toPx())
            if (values.size == 1) drawCircle(color, 4.dp.toPx(), Offset(size.width / 2, y(values[0])))
            if (values.size > 1) {
                val p = Path(); val last = ((values.size - 1) * g).toInt().coerceAtLeast(1)
                for (i in 0..last) { val x = size.width * i / (values.size - 1); if (i == 0) p.moveTo(x, y(values[i])) else p.lineTo(x, y(values[i])) }
                drawPath(p, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)); drawCircle(color, 5.dp.toPx(), Offset(size.width * last / (values.size - 1), y(values[last])))
            }
        }
        AxisLabels(labels)
    }
}
