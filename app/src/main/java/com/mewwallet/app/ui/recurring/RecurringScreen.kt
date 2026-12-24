package com.mewwallet.app.ui.recurring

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
import androidx.compose.ui.text.input.KeyboardType
import com.mewwallet.app.ui.transactions.AccountPicker
import com.mewwallet.app.ui.transactions.CategoryPicker

private fun label(f: Frequency) = when (f) { Frequency.WEEKLY -> t("ทุกสัปดาห์", "Weekly"); Frequency.MONTHLY -> t("ทุกเดือน", "Monthly"); Frequency.YEARLY -> t("ทุกปี", "Yearly") }

@Composable
fun RecurringScreen(vm: MainViewModel, back: () -> Unit) {
    val w by vm.wallet.collectAsState(); val today = LocalDate.now(BANGKOK)
    var edit by remember { mutableStateOf<RecurringExpenseEntity?>(null) }; var pay by remember { mutableStateOf<RecurringExpenseEntity?>(null) }
    Page(t("รายจ่ายประจำ", "Recurring bills"), back) {
        if (w.loaded && w.recurring.isEmpty()) EmptyState(Mood.THINKING, t("ให้ช่วยเตือนบิลไหนดี", "Which bills should I remind you of?"), t("เช่น ค่าเช่า ค่าเน็ต Netflix", "Rent, internet, Netflix…"))
        w.recurring.forEach { r ->
            val d = r.nextDueDay - today.toEpochDay()
            MewCard {
                Row(verticalAlignment = Alignment.CenterVertically) { val c = w.category(r.categoryId); Badge(Emoji.of(c?.icon ?: "fee"), c?.color ?: Palette[5]); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(r.name, style = MaterialTheme.typography.titleMedium)
                    Text(label(r.frequency) + " · " + when { !r.active -> t("หยุดไว้", "Paused"); d < 0 -> t("เลยกำหนด ${-d} วัน", "${-d} day(s) late"); d == 0L -> t("ครบกำหนดวันนี้", "Due today"); else -> t("ครบกำหนด ", "Due ") + dateLabel(LocalDate.ofEpochDay(r.nextDueDay)) }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    r.lastPaidDay?.let { Text(t("จ่ายล่าสุด ", "Last paid ") + ThaiDates.format(LocalDate.ofEpochDay(it), !Lang.english), style = MaterialTheme.typography.bodySmall) } }; Text(Money.formatBaht(r.amountSatang), style = MaterialTheme.typography.titleMedium.money) }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { SecondaryButton(t("แก้ไข", "Edit"), Modifier.weight(1f)) { edit = r }; PrimaryButton(t("จ่ายแล้ว", "Paid"), Modifier.weight(1f), enabled = r.active) { pay = r } }
            }
        }
        PrimaryButton(t("เพิ่มรายจ่ายประจำ", "Add a bill")) { edit = RecurringExpenseEntity(name = "", amountSatang = 0, anchorDay = today.toEpochDay(), nextDueDay = today.toEpochDay(), frequency = Frequency.MONTHLY) }
    }
    pay?.let { r ->
        val hit = Recurring.matchPayment(r, w.transactions)
        if (hit != null) Confirm(t("เจอรายการที่จ่ายแล้ว", "Found the payment"), t("มีรายจ่าย ${Money.formatBaht(hit.amountSatang)} เมื่อ ${dateLabel(hit.transactionTime.toBangkok().toLocalDate())} อยู่แล้ว ใช้รายการนี้เลยไหม จะไม่บันทึกซ้ำ", "There is already ${Money.formatBaht(hit.amountSatang)} on ${dateLabel(hit.transactionTime.toBangkok().toLocalDate())}. Use it? Nothing will be counted twice."), t("ใช้รายการนี้", "Use it"), onDismiss = { pay = null }) { pay = null; vm.act(t("เรียบร้อย ♡", "Done ♡")) { vm.repo.payBill(r, hit, today) } }
        else if (r.accountId == null) Confirm(t("เลือกบัญชีก่อนนะ", "Choose an account first"), t("บิลนี้ยังไม่ได้เลือกบัญชีที่ใช้จ่าย", "This bill has no payment account yet"), t("แก้ไขบิล", "Edit bill"), onDismiss = { pay = null }) { pay = null; edit = r }
        else Confirm(t("บันทึกว่าจ่ายแล้ว", "Mark as paid"), t("จะบันทึกรายจ่าย ${Money.formatBaht(r.amountSatang)} จาก ${w.account(r.accountId)?.name}", "An expense of ${Money.formatBaht(r.amountSatang)} from ${w.account(r.accountId)?.name} will be saved"), t("บันทึก", "Save"), onDismiss = { pay = null }) { pay = null; vm.act(t("เรียบร้อย ♡", "Done ♡"), true) { vm.repo.payBill(r, null, today) } }
    }
    edit?.let { BillEditor(vm, w, it) { edit = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BillEditor(vm: MainViewModel, w: Wallet, r: RecurringExpenseEntity, close: () -> Unit) {
    var name by remember { mutableStateOf(r.name) }; var amount by remember { mutableStateOf(if (r.amountSatang > 0) Money.plain(r.amountSatang) else "") }; var due by remember { mutableLongStateOf(r.nextDueDay) }; var f by remember { mutableStateOf(r.frequency) }
    var acc by remember { mutableStateOf(r.accountId) }; var cat by remember { mutableStateOf(r.categoryId) }; var remind by remember { mutableStateOf(r.remindDaysBefore.toString()) }; var active by remember { mutableStateOf(r.active) }; var pick by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = close) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 30.dp).verticalScrollCompat(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (r.id == 0L) Chips(listOf("ค่าเช่า" to "rent", "ค่าโทรศัพท์" to "phone", "ค่าอินเทอร์เน็ต" to "internet", "ค่าน้ำ" to "water", "ค่าไฟ" to "electric", "Netflix" to "entertainment", "Spotify" to "entertainment", "ค่าผ่อนสินค้า" to "shopping"), null, { it.first }) { (n, code) -> name = n; cat = w.categories.firstOrNull { it.code == code }?.id }
            Field(name, t("ชื่อรายการ", "Name")) { name = it.take(60) }; MoneyField(amount, t("จำนวนเงิน", "Amount")) { amount = it }; Chips(Frequency.entries, f, { label(it) }) { f = it }
            SecondaryButton("📅 " + t("ครบกำหนดครั้งถัดไป ", "Next due ") + ThaiDates.format(LocalDate.ofEpochDay(due), !Lang.english)) { pick = true }
            Field(remind, t("เตือนล่วงหน้ากี่วัน", "Remind how many days before"), keyboard = KeyboardType.Number) { v -> remind = v.filter(Char::isDigit).take(2) }
            AccountPicker(t("จ่ายจากบัญชี", "Pay from"), w, acc) { acc = it }; CategoryPicker(w, TxType.EXPENSE, cat) { cat = it }
            SwitchRow(t("เปิดใช้งาน", "Active"), checked = active) { active = it }
            PrimaryButton(t("บันทึก", "Save"), enabled = name.isNotBlank() && (Money.parse(amount) ?: 0) > 0) {
                val v = r.copy(name = name.trim(), amountSatang = Money.parse(amount) ?: 0, nextDueDay = due, anchorDay = if (due != r.nextDueDay || r.id == 0L || f != r.frequency) due else r.anchorDay, frequency = f, accountId = acc, categoryId = cat, remindDaysBefore = remind.toIntOrNull() ?: 0, active = active)
                vm.act(t("บันทึกแล้ว", "Saved")) { vm.repo.saveRecurring(v) }; close()
            }
            if (r.id != 0L) SecondaryButton(t("ลบบิลนี้", "Delete this bill"), danger = true) { vm.act(t("ลบแล้ว", "Deleted")) { vm.repo.deleteRecurring(r) }; close() }
        }
    }
    if (pick) PickDate(LocalDate.ofEpochDay(due), { pick = false }) { due = it.toEpochDay() }
}
