package com.mewwallet.app.ui.dashboard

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
import androidx.compose.ui.graphics.Brush
import java.time.LocalTime

private fun greeting(name: String, now: LocalTime) = when (now.hour) {
    in 5..10 -> t("สวัสดีตอนเช้านะ$name ♡", "Good morning, $name ♡"); in 11..17 -> t("วันนี้เป็นยังไงบ้าง$name", "How is your day, $name?")
    in 18..21 -> t("พักผ่อนบ้างนะ$name", "Take it easy tonight, $name"); else -> t("ฝันดีนะ$name ♡", "Sweet dreams, $name ♡")
}

@Composable
fun DashboardScreen(vm: MainViewModel, go: (String) -> Unit) {
    val w by vm.wallet.collectAsState(); val p by vm.prefs.collectAsState()
    val today = LocalDate.now(BANGKOK); val month = YearMonth.from(today); val x = LocalExtra.current; val hide = p.hideBalance
    val now = remember(w) { Ledger.totals(w.transactions, month.range()) }; val before = remember(w) { Ledger.totals(w.transactions, Analytics.sameDaysLastMonth(today)) }
    val budgets = remember(w) { w.budgetStates(month) }
    val alerts = w.waiting.size + w.transferPairs.size + Recurring.dueSoon(w.recurring, today).size + budgets.count { it.percent >= 80 }
    fun money(v: Long) = if (hide) "••••••" else Money.formatBaht(v)

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxSize().statusBars(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val photo = w.settings[Wallet.PROFILE]?.takeIf { it.isNotEmpty() }
                    if (photo != null) com.mewwallet.app.ui.transactions.VaultImage(vm.g.vault, photo, Modifier.size(54.dp).clip(CircleShape), crop = true) else MewCat(Mood.HAPPY, 54.dp, breathe = true)
                    Text(greeting(w.nickname, LocalTime.now(BANGKOK)), Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleLarge)
                    BadgedBox(badge = { if (alerts > 0) Badge { Text("$alerts") } }) { IconButton(onClick = { go("alerts") }) { MewIcon(R.drawable.ic_bell, t("ศูนย์แจ้งเตือน", "Notifications")) } }
                }
            }
            if (!w.loaded) { item { Skeleton(210.dp) }; item { Skeleton(90.dp) }; item { Skeleton(180.dp) }; return@LazyColumn }
            item {
                Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(Brush.linearGradient(listOf(x.heroStart, x.heroEnd))).padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val ink = if (x.dark) Color(0xFFFFF3F7) else MewColors.Text
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("ยอดเงินรวมที่แอปคำนวณ", "Total worked out by the app"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = ink)
                        IconButton(onClick = { vm.setPrefs { it.copy(hideBalance = !it.hideBalance) } }) { MewIcon(if (hide) R.drawable.ic_eye_off else R.drawable.ic_eye, if (hide) t("แสดงยอดเงิน", "Show amounts") else t("ซ่อนยอดเงิน", "Hide amounts"), tint = ink) }
                    }
                    Text(money(w.netWorth.assets), style = MaterialTheme.typography.displaySmall.money, color = ink, maxLines = 1)
                    if (w.netWorth.debt > 0) Text(t("หนี้บัตรเครดิต ", "Card debt ") + money(w.netWorth.debt), style = MaterialTheme.typography.bodyMedium.money, color = ink)
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(Triple(t("รายรับเดือนนี้", "Income"), now.income, TxType.INCOME), Triple(t("รายจ่ายเดือนนี้", "Expense"), now.expense, TxType.EXPENSE)).forEach { (l, v, ty) ->
                            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surface.copy(alpha = .82f)).padding(12.dp)) { Text(l, style = MaterialTheme.typography.bodySmall); Text(if (hide) "••••" else signed(ty, v), style = MaterialTheme.typography.titleMedium.money, color = amountColor(ty), maxLines = 1) }
                        }
                    }
                    val diff = Analytics.changePercent(now.expense, before.expense)
                    Text(t("คงเหลือเดือนนี้ ", "Left this month ") + money(now.net) + if (diff != null && !hide) t(" · รายจ่าย${if (diff <= 0) "น้อยกว่า" else "มากกว่า"}ช่วงเดียวกันเดือนก่อน ${kotlin.math.abs(diff)}%", " · spending ${kotlin.math.abs(diff)}% ${if (diff <= 0) "below" else "above"} the same days last month") else "", style = MaterialTheme.typography.bodySmall, color = ink)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple(R.drawable.ic_plus, t("รายรับ", "Income"), "edit/0/INCOME"), Triple(R.drawable.ic_minus, t("รายจ่าย", "Expense"), "edit/0/EXPENSE"), Triple(R.drawable.ic_camera, t("สแกนสลิป", "Scan slip"), "scan"), Triple(R.drawable.ic_swap, t("โอนบัญชี", "Transfer"), "edit/0/TRANSFER")).forEach { (i, l, r) ->
                        Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable { go(r) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(52.dp).clip(RoundedCornerShape(19.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) { MewIcon(i, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                            Text(l, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            if (p.sweetMessages) item {
                val m = remember(w, today) { Analytics.message(w.transactions, budgets, w.goalStates, today) { id -> w.category(id)?.let { it.name to it.nameEn.ifBlank { it.name } } ?: ("รวม" to "monthly") } }
                MewCard { Row(verticalAlignment = Alignment.CenterVertically) { MewCat(m.mood, 66.dp, breathe = true); Text(t(m.thai, m.english), Modifier.padding(start = 14.dp), style = MaterialTheme.typography.titleMedium) } }
            }
            val saving = w.goalStates.filter { !it.done }.mapNotNull { w.daily(it, today.toEpochDay()) }.filter { !it.savedToday }
            if (saving.isNotEmpty()) item { MewCard(onClick = { go("goals") }) { Row(verticalAlignment = Alignment.CenterVertically) { MewCat(Mood.SAVING, 54.dp); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(t("🎲 วันนี้หยอดกระปุกกัน", "🎲 Today's piggy bank draw"), style = MaterialTheme.typography.titleMedium); Text(saving.first().let { s -> s.goal.goal.name + " · " + (s.draw?.let { if (hide) "••••" else Money.formatBaht(it.amount) } ?: t("ยังไม่ได้สุ่ม", "not drawn yet")) }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; MewIcon(R.drawable.ic_next, null) } } }
            if (w.accounts.isEmpty()) item { MewCard(onClick = { go("account/0") }) { Text(t("👛 เพิ่มบัญชีแรก เพื่อเริ่มจดรายการ", "👛 Add your first account to start"), style = MaterialTheme.typography.titleMedium) } }
            val due = Recurring.dueSoon(w.recurring, today, 7)
            if (due.isNotEmpty()) item { MewCard(onClick = { go("recurring") }) { Text(t("ใกล้ครบกำหนด", "Due soon"), style = MaterialTheme.typography.titleMedium); due.take(3).forEach { r -> Row(Modifier.padding(top = 8.dp)) { Text(r.name, Modifier.weight(1f)); Text(dateLabel(LocalDate.ofEpochDay(r.nextDueDay)) + "  " + if (hide) "••••" else Money.formatBaht(r.amountSatang), style = MaterialTheme.typography.bodyMedium.money, color = MaterialTheme.colorScheme.onSurfaceVariant) } } } }
            val slices = Analytics.byCategory(w.transactions, month.range())
            if (now.income + now.expense > 0) item { MewCard(onClick = { go("reports") }) { Text(t("6 เดือนล่าสุด", "Last 6 months"), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(10.dp))
                IncomeExpenseBars(remember(w) { Analytics.buckets(w.transactions, month.minusMonths(5).atDay(1), month.plusMonths(1).atDay(1)) }, true, hide) } }
            if (slices.isNotEmpty()) item { MewCard(onClick = { go("reports") }) { Text(t("เดือนนี้ใช้กับอะไรบ้าง", "Where it went this month"), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(12.dp)); DonutWithLegend(slices, w, hide) } }
            item { SectionTitle(t("งบประมาณ", "Budgets"), t("จัดการ", "Manage")) { go("budgets") } }
            item { if (budgets.isEmpty()) MewCard(onClick = { go("budgets") }) { Text(t("ตั้งงบเล็ก ๆ ให้เดือนนี้กันไหม ♡", "Set a small budget for this month? ♡")) } else MewCard { budgets.sortedByDescending { it.percent }.take(3).forEach { b -> com.mewwallet.app.ui.budgets.BudgetLine(b, w, hide) } } }
            item { SectionTitle("Mew's Dream", t("ดูทั้งหมด", "See all")) { go("goals") } }
            item { if (w.goals.isEmpty()) MewCard(onClick = { go("goals") }) { Text(t("มีอะไรที่อยากเก็บเงินไว้ทำบ้างนะ ♡", "What are you dreaming of saving for? ♡")) } else MewCard(onClick = { go("goals") }) { w.goalStates.take(2).forEach { g -> Text(Emoji.of(g.goal.icon) + " " + g.goal.name + "  ${g.percent}%", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 6.dp)); ProgressLine(g.percent / 100f, Color(g.goal.color)) } } }
            item { SectionTitle(t("รายการล่าสุด", "Latest"), t("ดูทั้งหมด", "See all")) { go("list") } }
            item { MewCard { if (w.transactions.isEmpty()) EmptyState(Mood.SLEEPY, t("ยังไม่มีรายการ", "Nothing yet"), null, t("เพิ่มรายการแรก", "Add the first one")) { go("edit/0/EXPENSE") } else w.transactions.take(5).forEach { tx -> TxRow(tx, w, hide) { go("detail/${tx.id}") } } } }
        }
    }
}

@Composable
fun AlertsScreen(vm: MainViewModel, back: () -> Unit, go: (String) -> Unit) {
    val w by vm.wallet.collectAsState(); val today = LocalDate.now(BANGKOK)
    Page(t("ศูนย์แจ้งเตือน", "Notifications"), back) {
        val due = Recurring.dueSoon(w.recurring, today); val near = w.budgetStates(YearMonth.from(today)).filter { it.percent >= (it.thresholds.firstOrNull() ?: 80) }; val review = w.waiting.size + w.transferPairs.size
        if (due.isEmpty() && near.isEmpty() && review == 0) EmptyState(Mood.SLEEPY, t("ไม่มีเรื่องให้กังวลเลย พักได้ ♡", "Nothing to worry about ♡"))
        if (review > 0) MewCard(onClick = { go("review") }) { Text(t("🔎 มี $review รายการรอตรวจ", "🔎 $review item(s) to review"), style = MaterialTheme.typography.titleMedium) }
        due.forEach { r -> val d = r.nextDueDay - today.toEpochDay(); MewCard(onClick = { go("recurring") }) { Text("🧾 ${r.name}", style = MaterialTheme.typography.titleMedium); Text(when { d < 0 -> t("เลยกำหนดมา ${-d} วัน จ่ายไปหรือยังนะ", "${-d} day(s) past due. Already paid?"); d == 0L -> t("ครบกำหนดวันนี้", "Due today"); else -> t("อีก $d วัน", "In $d day(s)") }) } }
        if (near.isNotEmpty()) MewCard(onClick = { go("budgets") }) { near.forEach { com.mewwallet.app.ui.budgets.BudgetLine(it, w, false) } }
    }
}
