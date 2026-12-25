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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.mewwallet.app.ui.transactions.VaultImage

@Composable
fun GoalsScreen(vm: MainViewModel, back: () -> Unit) {
    val w by vm.wallet.collectAsState(); val today = LocalDate.now(BANGKOK)
    var edit by remember { mutableStateOf<SavingsGoalEntity?>(null) }; var add by remember { mutableStateOf<GoalState?>(null) }; var party by remember { mutableStateOf(false) }; var dailyNew by remember { mutableStateOf(false) }; var drops by remember { mutableIntStateOf(0) }
    Page("Mew's Dream", back) {
        if (w.goals.isNotEmpty()) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { CoinDrop(drops, 150.dp) }
        if (w.loaded) {
            val free = Savings.unallocated(w.netWorth.assets, w.goalStates)
            Notice(if (free >= 0) t("เงินที่ยังไม่ได้กันไว้ ${Money.formatBaht(free)} — การออมคือการกันเงินที่มีอยู่ ไม่นับเป็นรายจ่าย", "${Money.formatBaht(free)} not set aside yet. Saving only labels money you already have.") else t("กันเงินไว้มากกว่ายอดที่มีอยู่ ${Money.formatBaht(-free)} ลองปรับดูนะ", "${Money.formatBaht(-free)} more is set aside than you have. Have a look."), "🐷")
            if (w.goals.isEmpty()) EmptyState(Mood.SAVING, t("สร้างความฝันแรกกันนะ ♡", "Create your first dream ♡"))
        }
        w.goalStates.forEach { g ->
            val daily = w.daily(g, today.toEpochDay())
            MewCard {
                g.goal.imageFile?.let { VaultImage(vm.g.vault, it, Modifier.fillMaxWidth().height(140.dp).clip(MaterialTheme.shapes.medium), crop = true); Spacer(Modifier.height(10.dp)) }
                Row(verticalAlignment = Alignment.CenterVertically) { Badge(Emoji.of(g.goal.icon), g.goal.color); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(g.goal.name, style = MaterialTheme.typography.titleMedium); Text("${Money.formatBaht(g.saved)} / ${Money.formatBaht(g.goal.targetSatang)}", style = MaterialTheme.typography.bodySmall.money) }; Text("${g.percent}%", style = MaterialTheme.typography.titleLarge.money) }
                Spacer(Modifier.height(10.dp)); ProgressLine(g.percent / 100f, Color(g.goal.color))
                Text(when { g.done -> t("เก่งมากเลย${w.nickname} ทำสำเร็จแล้วนะ ♡", "You did it, ${w.nickname} ♡"); g.goal.targetDay != null -> t("ถึง ", "By ") + ThaiDates.format(LocalDate.ofEpochDay(g.goal.targetDay), !Lang.english) + (g.perMonth(today)?.let { t(" · เก็บเดือนละ ${Money.formatBaht(it)}", " · ${Money.formatBaht(it)} a month") } ?: ""); else -> t("ค่อย ๆ เก็บไปด้วยกันนะ", "Little by little") }, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
                if (daily != null && !g.done) { DailyBox(vm, w, daily) { finished -> drops++; if (finished) party = true }; Spacer(Modifier.height(10.dp)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SecondaryButton(t("แก้ไข", "Edit"), Modifier.weight(1f)) { edit = g.goal }; if (daily == null || g.done) PrimaryButton(t("หยอดกระปุก", "Add money"), Modifier.weight(1f)) { add = g } else SecondaryButton(t("หยอดเพิ่ม / เอาออก", "Add or take out"), Modifier.weight(1f)) { add = g } }
            }
        }
        PrimaryButton(t("🎲 ออมสุ่มทุกวัน", "🎲 Random daily saving")) { dailyNew = true }
        if (w.goalStates.any { w.daily(it, today.toEpochDay()) != null }) ReminderHour(vm, w)
        SecondaryButton(t("สร้างเป้าหมายแบบปกติ", "New regular goal")) { edit = SavingsGoalEntity(name = "", targetSatang = 0, startDay = today.toEpochDay(), color = Palette[0], icon = "piggy") }
    }
    add?.let { g ->
        var v by remember(g) { mutableStateOf("") }; val n = Money.parse(v) ?: 0
        AlertDialog(onDismissRequest = { add = null }, title = { Text(g.goal.name) }, text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { MoneyField(v, t("จำนวนเงิน (บาท)", "Amount (THB)")) { v = it }; Text(t("ถ้าต้องใช้เงินก้อนนี้ กด “เอาออก” ได้เสมอ", "You can always take it back out"), style = MaterialTheme.typography.bodySmall) } },
            confirmButton = { TextButton(enabled = n > 0, onClick = { add = null; val finishes = !g.done && g.saved + n >= g.goal.targetSatang; vm.act { vm.repo.contribute(g.goal.id, n); drops++; if (finishes) party = true } }) { Text(t("หยอด", "Add")) } },
            dismissButton = { TextButton(enabled = n in 1..g.saved, onClick = { add = null; vm.act(t("เอาออกแล้ว", "Taken out")) { vm.repo.contribute(g.goal.id, -n) } }) { Text(t("เอาออก", "Take out")) } })
    }
    if (party) AlertDialog(onDismissRequest = { party = false }, confirmButton = { TextButton(onClick = { party = false }) { Text("♡") } }, text = { Box { FloatingHearts(Modifier.matchParentSize(), 12); Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { PopCat(Mood.CELEBRATION, 190.dp); Text(t("เก่งมากเลย${w.nickname} ทำสำเร็จแล้วนะ ♡", "You did it, ${w.nickname} ♡"), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) } } })
    if (dailyNew) DailyEditor(vm, today) { dailyNew = false }
    edit?.let { g -> GoalEditor(vm, g, w.goalStates.firstOrNull { it.goal.id == g.id }, w.goalStates.firstOrNull { it.goal.id == g.id }?.let { w.daily(it, today.toEpochDay()) } != null) { edit = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalEditor(vm: MainViewModel, g: SavingsGoalEntity, state: GoalState?, isDaily: Boolean, close: () -> Unit) {
    var name by remember { mutableStateOf(g.name) }; var amount by remember { mutableStateOf(if (g.targetSatang > 0) Money.plain(g.targetSatang) else "") }; var icon by remember { mutableStateOf(g.icon) }; var color by remember { mutableIntStateOf(g.color) }
    var end by remember { mutableStateOf(g.targetDay) }; var image by remember { mutableStateOf(g.imageFile) }; var pick by remember { mutableStateOf(false) }; var ask by remember { mutableStateOf(false) }; var daily by remember { mutableStateOf(isDaily) }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) vm.act { image = vm.storeImage(u) } }
    ModalBottomSheet(onDismissRequest = close) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 30.dp).verticalScrollCompat(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (g.id == 0L) Chips(listOf("piggy" to t("เงินเก็บ", "Savings"), "sea" to t("เที่ยวด้วยกัน", "A trip together"), "heart" to t("ของที่อยากได้", "Something I want"), "phone" to t("โทรศัพท์ใหม่", "New phone"), "shield" to t("เงินฉุกเฉิน", "Emergency fund"), "cake" to t("ของขวัญวันเกิด", "Birthday gift")), null, { Emoji.of(it.first) + " " + it.second }) { icon = it.first; name = it.second }
            Field(name, t("ชื่อเป้าหมาย", "Goal name")) { name = it.take(60) }; MoneyField(amount, t("จำนวนเงินเป้าหมาย", "Target amount")) { amount = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SecondaryButton(end?.let { "📅 " + ThaiDates.format(LocalDate.ofEpochDay(it), !Lang.english) } ?: t("📅 เลือกวันที่อยากให้ถึง", "📅 Pick a target date"), Modifier.weight(1f)) { pick = true }; if (end != null) TextButton(onClick = { end = null }) { Text(t("ไม่กำหนด", "None")) } }
            EmojiRow(listOf("piggy", "sea", "heart", "phone", "shield", "cake", "travel", "gift", "home", "car", "education", "star"), icon) { icon = it }; ColorRow(color) { color = it }
            SecondaryButton(if (image == null) t("🖼️ เลือกรูปความฝัน", "🖼️ Choose a picture") else t("เปลี่ยนรูป", "Change picture")) { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            if (state != null && !state.done) SwitchRow(t("สุ่มยอดออมทุกวัน", "Random amount every day"), t("ให้น้องเหมียวแบ่งยอดที่เหลือเป็นรายวันให้", "Mew Cat splits what is left into daily amounts"), daily) { daily = it; if (it && end == null) end = DailySaving.oneYear(LocalDate.now(BANGKOK)).toEpochDay() }
            PrimaryButton(t("บันทึก", "Save"), enabled = name.isNotBlank() && (Money.parse(amount) ?: 0) > 0) { val v = g.copy(name = name.trim(), targetSatang = Money.parse(amount) ?: 0, targetDay = end ?: if (daily) DailySaving.oneYear(LocalDate.now(BANGKOK)).toEpochDay() else null, icon = icon, color = color, imageFile = image); vm.act(t("บันทึกแล้ว ♡", "Saved ♡")) { vm.repo.saveGoal(v); if (state != null && daily != isDaily) vm.repo.setDaily(state, daily, LocalDate.now(BANGKOK).toEpochDay()) }; close() }
            if (g.id != 0L) SecondaryButton(t("ลบเป้าหมาย", "Delete goal"), danger = true) { ask = true }
        }
    }
    if (pick) PickDate(end?.let(LocalDate::ofEpochDay) ?: LocalDate.now(BANGKOK).plusMonths(6), { pick = false }) { end = it.toEpochDay() }
    if (ask) Confirm(t("ลบเป้าหมายนี้ไหม", "Delete this goal?"), t("เงินในบัญชีไม่หายไปไหน แค่ไม่ได้กันไว้แล้ว", "Your money stays in its accounts"), t("ลบ", "Delete"), true, onDismiss = { ask = false }) { vm.act(t("ลบแล้ว", "Deleted")) { vm.repo.deleteGoal(g) }; close() }
}
