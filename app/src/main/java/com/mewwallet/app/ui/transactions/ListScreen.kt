package com.mewwallet.app.ui.transactions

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

private enum class Span { ALL, TODAY, WEEK, MONTH, LAST_MONTH, CUSTOM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(vm: MainViewModel, go: (String) -> Unit) {
    val w by vm.wallet.collectAsState(); val p by vm.prefs.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }; var span by rememberSaveable { mutableStateOf(Span.ALL) }
    var type by rememberSaveable { mutableStateOf<TxType?>(null) }; var account by rememberSaveable { mutableStateOf<Long?>(null) }; var category by rememberSaveable { mutableStateOf<Long?>(null) }
    var source by rememberSaveable { mutableStateOf<TxSource?>(null) }; var min by rememberSaveable { mutableStateOf("") }; var max by rememberSaveable { mutableStateOf("") }
    val today = LocalDate.now(BANGKOK)
    var fromDay by rememberSaveable { mutableLongStateOf(today.withDayOfMonth(1).toEpochDay()) }; var toDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var filters by remember { mutableStateOf(false) }; var pick by remember { mutableIntStateOf(0) }
    val active = listOf(type, account, category, source, min.ifEmpty { null }, max.ifEmpty { null }, span.takeIf { it != Span.ALL }).count { it != null }

    val list = remember(w, query, span, type, account, category, source, min, max, fromDay, toDay) {
        val range = when (span) {
            Span.ALL -> null; Span.TODAY -> today to today; Span.WEEK -> today.minusDays(6) to today; Span.MONTH -> today.withDayOfMonth(1) to today.withDayOfMonth(today.lengthOfMonth())
            Span.LAST_MONTH -> today.minusMonths(1).let { it.withDayOfMonth(1) to it.withDayOfMonth(it.lengthOfMonth()) }; Span.CUSTOM -> LocalDate.ofEpochDay(minOf(fromDay, toDay)) to LocalDate.ofEpochDay(maxOf(fromDay, toDay))
        }?.let { (a, b) -> a.startMillis() until b.plusDays(1).startMillis() }
        val lo = Money.parse(min); val hi = Money.parse(max); val q = query.trim().lowercase()
        w.transactions.filter { x ->
            (range == null || x.transactionTime in range) && (type == null || x.type == type) && (account == null || x.accountId == account || x.destinationAccountId == account) && (category == null || x.categoryId == category) &&
                (source == null || x.source == source) && (lo == null || x.amountSatang >= lo) && (hi == null || x.amountSatang <= hi) &&
                (q.isEmpty() || listOf(x.merchantName, x.senderName, x.receiverName, x.description, x.referenceId, w.category(x.categoryId)?.label, w.account(x.accountId)?.name, Money.format(x.amountSatang), Money.plain(x.amountSatang)).any { it != null && it.lowercase().contains(q) })
        }.groupBy { it.transactionTime.toBangkok().toLocalDate() }.toList()
    }

    PageFrame(t("รายการ", "Transactions"), null, actions = {
        BadgedBox(badge = { if (active > 0) Badge { Text("$active") } }) { IconButton(onClick = { filters = true }) { MewIcon(R.drawable.ic_filter, t("ตัวกรอง", "Filters")) } }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Field(query, t("ค้นหาร้าน ชื่อ จำนวนเงิน", "Search shop, name, amount")) { query = it } }
            if (w.waiting.isNotEmpty()) item { MewCard(onClick = { go("review") }) { Row(verticalAlignment = Alignment.CenterVertically) { MewCat(Mood.THINKING, 48.dp); Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(t("${w.waiting.size} รายการรอตรวจ", "${w.waiting.size} to review"), style = MaterialTheme.typography.titleMedium); Text(t("ยังไม่นับรวมในยอด", "Not counted in totals yet"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; MewIcon(R.drawable.ic_next, null) } } }
            if (!w.loaded) items(4) { Skeleton(84.dp) }
            else if (list.isEmpty()) item { EmptyState(Mood.SLEEPY, if (w.transactions.isEmpty()) t("ยังไม่มีรายการเลย", "No transactions yet") else t("ไม่พบรายการที่ค้นหา", "Nothing matches"), action = if (w.transactions.isEmpty()) t("เพิ่มรายการแรก", "Add the first one") else t("ล้างตัวกรอง", "Clear filters")) {
                if (w.transactions.isEmpty()) go("edit/0/EXPENSE") else { query = ""; span = Span.ALL; type = null; account = null; category = null; source = null; min = ""; max = "" } } }
            items(list, key = { it.first.toEpochDay() }) { (day, rows) ->
                val sum = Ledger.totals(rows, Long.MIN_VALUE..Long.MAX_VALUE)
                MewCard {
                    Row { Text(dateLabel(day, today), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (sum.income > 0) Text(if (p.hideBalance) "••" else "+" + Money.format(sum.income), style = MaterialTheme.typography.labelMedium.money, color = amountColor(TxType.INCOME)); Spacer(Modifier.width(10.dp))
                        if (sum.expense > 0) Text(if (p.hideBalance) "••" else "−" + Money.format(sum.expense), style = MaterialTheme.typography.labelMedium.money, color = amountColor(TxType.EXPENSE)) }
                    rows.forEach { x -> TxRow(x, w, p.hideBalance) { go("detail/${x.id}") } }
                }
            }
        }
    }
    if (filters) ModalBottomSheet(onDismissRequest = { filters = false }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 30.dp).scrollable(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(t("ช่วงเวลา", "Period"), style = MaterialTheme.typography.titleSmall)
            Chips(Span.entries, span, { when (it) { Span.ALL -> t("ทั้งหมด", "All"); Span.TODAY -> t("วันนี้", "Today"); Span.WEEK -> t("7 วัน", "7 days"); Span.MONTH -> t("เดือนนี้", "This month"); Span.LAST_MONTH -> t("เดือนก่อน", "Last month"); Span.CUSTOM -> t("กำหนดเอง", "Custom") } }) { span = it }
            if (span == Span.CUSTOM) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SecondaryButton(dateLabel(LocalDate.ofEpochDay(fromDay)), Modifier.weight(1f)) { pick = 1 }; SecondaryButton(dateLabel(LocalDate.ofEpochDay(toDay)), Modifier.weight(1f)) { pick = 2 } }
            Text(t("ประเภท", "Type"), style = MaterialTheme.typography.titleSmall); Chips(TxType.entries, type, { typeLabel(it) }) { type = if (type == it) null else it; category = null }
            Text(t("บัญชี", "Account"), style = MaterialTheme.typography.titleSmall); Chips(w.accounts, w.account(account), { it.name }) { account = if (account == it.id) null else it.id }
            Text(t("หมวดหมู่", "Category"), style = MaterialTheme.typography.titleSmall); Chips(w.categories.filter { type == null || it.type == type }, w.category(category), { Emoji.of(it.icon) + " " + it.label }) { category = if (category == it.id) null else it.id }
            Text(t("แหล่งที่มา", "Source"), style = MaterialTheme.typography.titleSmall); Chips(TxSource.entries, source, { sourceLabel(it) }) { source = if (source == it) null else it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { MoneyField(min, t("ตั้งแต่ (บาท)", "From (THB)"), Modifier.weight(1f)) { min = it }; MoneyField(max, t("ถึง (บาท)", "To (THB)"), Modifier.weight(1f)) { max = it } }
            PrimaryButton(t("ดูผลลัพธ์", "Show results")) { filters = false }
        }
    }
    if (pick > 0) PickDate(LocalDate.ofEpochDay(if (pick == 1) fromDay else toDay), { pick = 0 }) { if (pick == 1) fromDay = it.toEpochDay() else toDay = it.toEpochDay() }
}

@Composable
private fun Modifier.scrollable(): Modifier = verticalScrollCompat()
