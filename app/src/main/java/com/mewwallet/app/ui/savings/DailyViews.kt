package com.mewwallet.app.ui.savings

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
import androidx.compose.ui.platform.LocalContext
import com.mewwallet.app.service.work.SavingWorker
import kotlinx.coroutines.delay

private fun whole(v: Long) = "฿" + Money.format(v).removeSuffix(".00")

/** Today's draw for one goal: draw, then "saved", then rest until tomorrow. */
@Composable
fun DailyBox(vm: MainViewModel, w: Wallet, s: DailyState, onSaved: (finished: Boolean) -> Unit) {
    val id = s.goal.goal.id; val animate = LocalExtra.current.animate
    var rolling by remember(id) { mutableStateOf(false) }; var face by remember(id) { mutableLongStateOf(0L) }; var working by remember(id) { mutableStateOf(false) }; var own by remember(id) { mutableStateOf<String?>(null) }; var calendar by rememberSaveable(id) { mutableStateOf(false) }
    fun save(v: Long) { if (working) return; working = true; vm.act { try { if (vm.repo.saveDaily(id, v, s.today)) onSaved(v >= s.remaining) } finally { working = false } } }
    LaunchedEffect(rolling) { while (rolling) { face = kotlin.random.Random.nextLong(s.usual.first / 100, s.usual.last / 100 + 1) * 100; delay(70) } }
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val d = s.draw
        when {
            rolling -> { Text(t("น้องเหมียวกำลังสุ่ม…", "Mew Cat is drawing…"), style = MaterialTheme.typography.titleSmall); Text(whole(face), style = MaterialTheme.typography.displaySmall.money) }
            d == null -> {
                Text(t("วันนี้จะได้เท่าไหร่นะ", "What will it be today?"), style = MaterialTheme.typography.titleMedium)
                PrimaryButton(t("🎲 สุ่มยอดวันนี้", "🎲 Draw today's amount"), enabled = !working) { working = true; vm.act { try { rolling = animate; if (animate) delay(1100); vm.repo.drawDaily(id, s.today) } finally { rolling = false; working = false } } }
            }
            d.saved -> { Text(t("วันนี้ออมแล้ว ${whole(d.amount)} ♡", "Saved ${whole(d.amount)} today ♡"), style = MaterialTheme.typography.titleMedium); Text(t("เก่งมาก พรุ่งนี้มาสุ่มใหม่นะ", "Well done. Come back tomorrow."), style = MaterialTheme.typography.bodySmall) }
            else -> {
                val v = minOf(d.amount, s.remaining)
                Text(t("วันนี้ออม", "Save today"), style = MaterialTheme.typography.titleSmall); Text(whole(v), style = MaterialTheme.typography.displaySmall.money, color = MaterialTheme.colorScheme.primary)
                PrimaryButton(t("ออมแล้ว ♡", "Saved ♡"), enabled = !working) { save(v) }
                TextButton(onClick = { own = "" }) { Text(t("วันนี้ออมยอดอื่น", "Save a different amount")) }
            }
        }
        val days = w.contributions.filter { it.goalId == id && it.amountSatang > 0 }.map { it.createdAt.toBangkok().toLocalDate() }.toSet()
        val left = s.daysLeft - if (s.savedToday) 1 else 0
        Text(t("ออมมาแล้ว ${days.size} วัน · เหลืออีก $left วัน", "${days.size} day(s) saved · $left left"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { calendar = !calendar }) { Text(if (calendar) t("ซ่อนปฏิทิน", "Hide calendar") else t("📅 ดูปฏิทินการออม", "📅 Saving calendar")) }
        if (calendar) SavingCalendar(days, LocalDate.ofEpochDay(s.today))
        s.gentlerEnd?.let { end ->
            Text(t("ยอดต่อวันเริ่มสูงขึ้นแล้ว ไม่เป็นไรนะ เลื่อนวันครบกำหนดให้เบาลงได้", "The daily amount has grown. That's okay, you can move the end date."), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            SecondaryButton(t("เลื่อนเป็น ", "Move to ") + ThaiDates.format(LocalDate.ofEpochDay(end), !Lang.english)) { vm.act(t("เลื่อนให้แล้ว ♡", "Moved ♡")) { vm.repo.saveGoal(s.goal.goal.copy(targetDay = end)) } }
        }
    }
    own?.let { v -> val n = Money.parse(v) ?: 0
        AlertDialog(onDismissRequest = { own = null }, title = { Text(t("วันนี้ออมเท่าไหร่ดี", "How much today?")) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { MoneyField(v, t("จำนวนเงิน (บาท)", "Amount (THB)")) { own = it }; Text(t("แอปจะเฉลี่ยยอดวันที่เหลือให้ใหม่เอง", "The remaining days adjust by themselves"), style = MaterialTheme.typography.bodySmall) } },
            confirmButton = { TextButton(enabled = n > 0, onClick = { own = null; save(n) }) { Text(t("ออมแล้ว", "Saved")) } }, dismissButton = { TextButton(onClick = { own = null }) { Text(t("ยกเลิก", "Cancel")) } }) }
}

@Composable
private fun SavingCalendar(days: Set<LocalDate>, today: LocalDate) {
    var back by rememberSaveable { mutableIntStateOf(0) }; val month = YearMonth.from(today).minusMonths(back.toLong())
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { back++ }) { MewIcon(R.drawable.ic_back, t("เดือนก่อนหน้า", "Previous month")) }
            Text(ThaiDates.monthName(month.monthValue, !Lang.english) + " " + if (Lang.english) month.year else month.year + 543, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
            IconButton(onClick = { back-- }, enabled = back > 0) { MewIcon(R.drawable.ic_next, t("เดือนถัดไป", "Next month")) }
        }
        Row { (if (Lang.english) listOf("S", "M", "T", "W", "T", "F", "S") else listOf("อา", "จ", "อ", "พ", "พฤ", "ศ", "ส")).forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall) } }
        val lead = month.atDay(1).dayOfWeek.value % 7
        (0 until (lead + month.lengthOfMonth() + 6) / 7).forEach { r -> Row { (0..6).forEach { c ->
            val n = r * 7 + c - lead + 1; val date = if (n in 1..month.lengthOfMonth()) month.atDay(n) else null; val on = date != null && date in days
            Box(Modifier.weight(1f).height(36.dp).padding(2.dp).clip(CircleShape).background(when { on -> MaterialTheme.colorScheme.primaryContainer; date == today -> MaterialTheme.colorScheme.surface; else -> Color.Transparent }), contentAlignment = Alignment.Center) { if (date != null) Text(if (on) "$n♡" else "$n", style = MaterialTheme.typography.labelSmall, fontWeight = if (on || date == today) FontWeight.Bold else FontWeight.Normal) }
        } } }
    }
}

/** Mew only gives an amount. The app works out the range and everything else. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyEditor(vm: MainViewModel, today: LocalDate, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(t("ออมทุกวัน", "Daily saving")) }; var amount by rememberSaveable { mutableStateOf("") }; var months by rememberSaveable { mutableIntStateOf(12) }
    val target = Money.parse(amount)?.takeIf { it > 0 }; val end = today.plusMonths(months.toLong()).minusDays(1); val days = DailySaving.daysLeft(today.toEpochDay(), end.toEpochDay())
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 30.dp).verticalScrollCompat(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(t("🎲 ออมสุ่มทุกวัน", "🎲 Random daily saving"), style = MaterialTheme.typography.titleLarge)
            MoneyField(amount, t("อยากเก็บให้ได้เท่าไหร่ (บาท)", "How much do you want to save? (THB)")) { amount = it }
            Chips(listOf(3, 6, 12), months, { if (it == 12) t("1 ปี", "1 year") else t("$it เดือน", "$it months") }) { months = it }
            Field(name, t("ชื่อเป้าหมาย", "Goal name")) { name = it.take(60) }
            if (target != null) { val r = DailySaving.range(target, days); Notice(t("เฉลี่ยวันละประมาณ ${whole(target / days / 100 * 100)} น้องเหมียวจะสุ่มให้ราว ${whole(r.first)}–${whole(r.last)} ครบวันที่ ${ThaiDates.format(end)}", "About ${whole(target / days / 100 * 100)} a day. Draws will be around ${whole(r.first)}–${whole(r.last)}, until ${ThaiDates.format(end, false)}"), "🐷") }
            PrimaryButton(t("เริ่มออมกัน ♡", "Start saving ♡"), enabled = target != null && name.isNotBlank()) {
                val g = SavingsGoalEntity(name = name.trim(), targetSatang = target ?: 0, startDay = today.toEpochDay(), targetDay = end.toEpochDay(), color = Palette[0], icon = "piggy")
                vm.act(t("เริ่มแล้ว มาสุ่มวันแรกกัน ♡", "Started. Draw your first day ♡")) { vm.repo.createDailyGoal(g, today.toEpochDay()) }; close()
            }
        }
    }
}

@Composable
fun ReminderHour(vm: MainViewModel, w: Wallet) {
    val c = LocalContext.current.applicationContext; val now = w.settings[Wallet.SAVING_HOUR] ?: "${SavingWorker.DEFAULT_HOUR}"
    MewCard {
        Text(t("⏰ เตือนให้หยอดกระปุก", "⏰ Piggy bank reminder"), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(6.dp))
        Chips(listOf("off", "8", "12", "18", "20", "21"), now, { if (it == "off") t("ไม่เตือน", "Off") else "$it:00" }) { h -> vm.act { vm.repo.putSetting(Wallet.SAVING_HOUR, h); h.toIntOrNull()?.let { SavingWorker.schedule(c, it, replace = true) } } }
        Text(t("เตือนเฉพาะวันที่ยังไม่ได้ออม เวลาอาจคลาดเคลื่อนเล็กน้อย", "Only on days you have not saved yet. The time may vary a little."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
