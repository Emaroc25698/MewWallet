package com.mewwallet.app.ui.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mewwallet.app.R
import com.mewwallet.app.data.entity.*
import com.mewwallet.app.data.repository.*
import com.mewwallet.app.domain.model.*
import com.mewwallet.app.domain.usecase.*
import com.mewwallet.app.ui.MainViewModel
import com.mewwallet.app.ui.components.*
import com.mewwallet.app.ui.mascot.*
import com.mewwallet.app.ui.theme.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private enum class Period { DAY, WEEK, MONTH, YEAR, CUSTOM }

@Composable
fun ReportsScreen(vm: MainViewModel, go: (String) -> Unit) {
    val w by vm.wallet.collectAsState(); val p by vm.prefs.collectAsState(); val hide = p.hideBalance; val today = LocalDate.now(BANGKOK)
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }; var shift by rememberSaveable { mutableIntStateOf(0) }; var a by rememberSaveable { mutableLongStateOf(today.minusDays(29).toEpochDay()) }; var b by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }; var pick by remember { mutableIntStateOf(0) }
    fun window(s: Int): Pair<LocalDate, LocalDate> = when (period) {
        Period.DAY -> today.plusDays(s.toLong()).let { it to it.plusDays(1) }
        Period.WEEK -> today.minusDays((today.dayOfWeek.value - 1).toLong()).plusWeeks(s.toLong()).let { it to it.plusWeeks(1) }
        Period.MONTH -> YearMonth.from(today).plusMonths(s.toLong()).let { it.atDay(1) to it.plusMonths(1).atDay(1) }
        Period.YEAR -> LocalDate.of(today.year + s, 1, 1).let { it to it.plusYears(1) }
        Period.CUSTOM -> { val from = LocalDate.ofEpochDay(minOf(a, b)); val to = LocalDate.ofEpochDay(maxOf(a, b)).plusDays(1); val n = ChronoUnit.DAYS.between(from, to) * -s; from.minusDays(n) to to.minusDays(n) }
    }
    val (from, to) = window(shift); val range = from.startMillis() until to.startMillis(); val prev = window(shift - 1).let { (x, y) -> x.startMillis() until y.startMillis() }
    val now = remember(w, from, to) { Ledger.totals(w.transactions, range) }; val before = remember(w, from, to) { Ledger.totals(w.transactions, prev) }
    val buckets = remember(w, from, to) { Analytics.buckets(w.transactions, from, to) }; val slices = remember(w, from, to) { Analytics.byCategory(w.transactions, range) }; val shops = remember(w, from, to) { Analytics.topMerchants(w.transactions, range) }
    fun money(v: Long) = if (hide) "••••" else Money.formatBaht(v)
    val monthly = ChronoUnit.DAYS.between(from, to) > 31

    Page(t("รายงาน", "Reports"), null, actions = { TextButton(onClick = { go("export") }) { Text(t("ส่งออก", "Export")) } }) {
        Chips(Period.entries, period, { when (it) { Period.DAY -> t("วัน", "Day"); Period.WEEK -> t("สัปดาห์", "Week"); Period.MONTH -> t("เดือน", "Month"); Period.YEAR -> t("ปี", "Year"); Period.CUSTOM -> t("กำหนดเอง", "Custom") } }) { period = it; shift = 0 }
        if (period == Period.CUSTOM) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SecondaryButton(ThaiDates.format(from, !Lang.english), Modifier.weight(1f)) { pick = 1 }; SecondaryButton(ThaiDates.format(to.minusDays(1), !Lang.english), Modifier.weight(1f)) { pick = 2 } }
        else Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { shift-- }) { MewIcon(R.drawable.ic_back, t("ก่อนหน้า", "Previous")) }
            Text(when (period) { Period.DAY -> dateLabel(from); Period.MONTH -> ThaiDates.monthName(from.monthValue, !Lang.english) + " " + if (Lang.english) from.year else from.year + 543; Period.YEAR -> if (Lang.english) "${from.year}" else "พ.ศ. ${from.year + 543}"; else -> ThaiDates.format(from, !Lang.english) + " – " + ThaiDates.format(to.minusDays(1), !Lang.english) }, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { shift++ }, enabled = shift < 0) { MewIcon(R.drawable.ic_next, t("ถัดไป", "Next"), tint = if (shift < 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant) }
        }
        if (!w.loaded) { Skeleton(140.dp); Skeleton(200.dp); return@Page }
        if (now.income == 0L && now.expense == 0L) { EmptyState(Mood.SLEEPY, t("ช่วงนี้ยังไม่มีข้อมูล", "No data for this period"), t("จดรายการสักหน่อย แล้วกราฟจะโผล่มาเอง", "Add a few items and the charts will appear")); return@Page }
        MewCard {
            Row { listOf(Triple(t("รายรับรวม", "Income"), now.income, TxType.INCOME), Triple(t("รายจ่ายรวม", "Expense"), now.expense, TxType.EXPENSE)).forEach { (l, v, ty) -> Column(Modifier.weight(1f)) { Text(l, style = MaterialTheme.typography.bodySmall); Text(money(v), style = MaterialTheme.typography.titleLarge.money, color = amountColor(ty)) } } }
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
            // Days that have not happened yet must not lower the daily average.
            val days = ChronoUnit.DAYS.between(from, minOf(to, today.plusDays(1))).coerceAtLeast(1)
            Line(t("รายรับหักรายจ่าย", "Net"), money(now.net)); Line(t("ใช้เฉลี่ยต่อวัน", "Average per day"), money(now.expense / days)); now.savingRate?.let { Line(t("อัตราการออม", "Saving rate"), "$it%") }
            Analytics.changePercent(now.expense, before.expense)?.let { Line(t("รายจ่ายเทียบช่วงก่อนหน้า", "Spending vs previous period"), (if (it > 0) "+" else "") + "$it%") }
            slices.firstOrNull()?.let { Line(t("ใช้มากที่สุดกับ", "Most spent on"), (w.category(it.categoryId)?.label ?: t("ยังไม่จัดหมวดหมู่", "Uncategorised")) + " ${it.percent}%") }
        }
        if (buckets.size > 1) {
            MewCard { Text(t("รายรับ–รายจ่าย", "Income and expense"), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(10.dp)); IncomeExpenseBars(buckets, monthly, hide) }
            val seen = buckets.filter { it.start <= today }; val labels = seen.map { if (monthly) ThaiDates.shortMonth(it.start.monthValue, !Lang.english) else it.start.dayOfMonth.toString() }
            MewCard { Text(t("แนวโน้มค่าใช้จ่ายสะสม", "Spending so far"), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(10.dp)); LineChart(remember(seen) { var s = 0L; seen.map { s += it.totals.expense; s } }, labels, LocalExtra.current.expense, t("กราฟเส้นรายจ่ายสะสม", "Running total of spending")) }
            MewCard { Text(t("แนวโน้มเงินเหลือเก็บสะสม", "Savings trend"), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(10.dp)); LineChart(remember(seen) { var s = 0L; seen.map { s += it.totals.net; s } }, labels, LocalExtra.current.income, t("กราฟเส้นเงินเหลือเก็บสะสม", "Running total of money kept")) }
        }
        if (slices.isNotEmpty()) MewCard { Text(t("แยกตามหมวดหมู่", "By category"), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(12.dp)); DonutWithLegend(slices, w, hide); Spacer(Modifier.height(12.dp)); slices.forEach { s -> Line(Emoji.of(w.category(s.categoryId)?.icon ?: "unknown") + " " + (w.category(s.categoryId)?.label ?: t("ยังไม่จัดหมวดหมู่", "Uncategorised")), money(s.amount)) } }
        if (shops.isNotEmpty()) MewCard { Text(t("ร้านที่ใช้บ่อย", "Shops you visit most"), style = MaterialTheme.typography.titleMedium); shops.forEach { (n, c, v) -> Line("$n · $c " + t("ครั้ง", "×"), money(v)) } }
    }
    if (pick > 0) PickDate(LocalDate.ofEpochDay(if (pick == 1) a else b), { pick = 0 }) { if (pick == 1) a = it.toEpochDay() else b = it.toEpochDay() }
}

@Composable
private fun Line(k: String, v: String) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(v, style = MaterialTheme.typography.titleSmall.money) }
