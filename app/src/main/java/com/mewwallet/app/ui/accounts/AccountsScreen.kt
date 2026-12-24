package com.mewwallet.app.ui.accounts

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

@Composable
fun AccountsScreen(vm: MainViewModel, back: () -> Unit, go: (String) -> Unit) {
    val w by vm.wallet.collectAsState()
    Page(t("บัญชี", "Accounts"), back) {
        Notice(t("ยอดคำนวณจากรายการในแอป ไม่ใช่ยอดธนาคารแบบ Real-time", "Balances are worked out from this app, not live from the bank"))
        if (w.loaded && w.accounts.isEmpty()) EmptyState(Mood.SAVING, t("ยังไม่มีบัญชี", "No accounts yet"))
        if (w.accounts.isNotEmpty()) MewCard { Row { Column(Modifier.weight(1f)) { Text(t("สินทรัพย์", "Assets"), style = MaterialTheme.typography.bodySmall); Text(Money.formatBaht(w.netWorth.assets), style = MaterialTheme.typography.titleLarge.money) }; Column(Modifier.weight(1f)) { Text(t("หนี้บัตรเครดิต", "Card debt"), style = MaterialTheme.typography.bodySmall); Text(Money.formatBaht(w.netWorth.debt), style = MaterialTheme.typography.titleLarge.money, color = amountColor(TxType.EXPENSE)) } } }
        w.accounts.forEach { a ->
            val sum = Ledger.totals(w.transactions.filter { it.accountId == a.id }, Long.MIN_VALUE..Long.MAX_VALUE); val b = w.balances[a.id] ?: 0
            MewCard(onClick = { go("account/${a.id}") }) {
                Row(verticalAlignment = Alignment.CenterVertically) { Badge(Emoji.of(a.icon), a.color); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(a.name + if (a.archived) t(" (เก็บแล้ว)", " (archived)") else "", style = MaterialTheme.typography.titleMedium); Text(listOfNotNull(accountTypeLabel(a.type), Bank.entries.firstOrNull { it.name == a.bank }?.let(::bankLabel), a.last4?.let { "•••$it" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Column(horizontalAlignment = Alignment.End) { Text(Money.formatBaht(if (a.type.isLiability && b < 0) -b else b), style = MaterialTheme.typography.titleMedium.money, color = if (a.type.isLiability && b < 0) amountColor(TxType.EXPENSE) else MaterialTheme.colorScheme.onSurface); if (a.type.isLiability && b < 0) Text(t("ยอดหนี้", "owed"), style = MaterialTheme.typography.labelSmall) } }
                Text(t("เข้า ", "In ") + Money.format(sum.income) + t(" · ออก ", " · Out ") + Money.format(sum.expense), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall.money, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        PrimaryButton(t("เพิ่มบัญชี", "Add account")) { go("account/0") }
    }
}

@Composable
fun AccountScreen(vm: MainViewModel, id: Long, back: () -> Unit, go: (String) -> Unit) {
    val w by vm.wallet.collectAsState()
    if (!w.loaded) { Page(t("บัญชี", "Account"), back) { Skeleton(200.dp) }; return }
    val old = w.accounts.firstOrNull { it.id == id }
    AccountEditor(old, back, onDelete = old?.let { a -> { vm.act(t("เรียบร้อย", "Done")) { vm.repo.removeAccount(a) }; back() } }, extra = {
        val rows = w.transactions.filter { it.accountId == id || it.destinationAccountId == id }
        if (old != null && rows.isNotEmpty()) { SectionTitle(t("ประวัติ", "History")); MewCard { rows.take(30).forEach { x -> TxRow(x, w) { go("detail/${x.id}") } } } }
    }) { a -> vm.act(t("บันทึกบัญชีแล้ว ♡", "Account saved ♡")) { vm.repo.saveAccount(a) }; back() }
}

@Composable
fun AccountEditor(old: AccountEntity?, back: (() -> Unit)?, onDelete: (() -> Unit)? = null, extra: @Composable () -> Unit = {}, onSave: (AccountEntity) -> Unit) {
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }; var type by rememberSaveable { mutableStateOf(old?.type ?: AccountType.BANK) }; var bank by rememberSaveable { mutableStateOf(old?.bank) }; var last4 by rememberSaveable { mutableStateOf(old?.last4.orEmpty()) }
    var open by rememberSaveable { mutableStateOf(old?.openingSatang?.let { Money.plain(if (old.type.isLiability) -it else it) }.orEmpty()) }; var color by rememberSaveable { mutableIntStateOf(old?.color ?: Palette[0]) }; var icon by rememberSaveable { mutableStateOf(old?.icon ?: "bank") }; var ask by remember { mutableStateOf(false) }
    val amount = if (open.isBlank()) 0L else Money.parse(open)
    Page(if (old == null) t("เพิ่มบัญชี", "Add account") else t("แก้ไขบัญชี", "Edit account"), back) {
        Chips(AccountType.entries, type, { accountTypeLabel(it) }) { type = it; if (old == null) icon = when (it) { AccountType.CASH -> "cash"; AccountType.CREDIT_CARD -> "card"; AccountType.SAVINGS -> "piggy"; AccountType.E_WALLET -> "wallet"; AccountType.BANK -> "bank" } }
        if (type != AccountType.CASH) Chips(Bank.entries, Bank.entries.firstOrNull { it.name == bank }, { bankLabel(it) }) { bank = it.name; if (name.isBlank()) name = bankLabel(it) }
        Field(name, t("ชื่อบัญชี", "Account name")) { name = it.take(40) }
        if (type != AccountType.CASH) { Field(last4, t("เลขบัญชีบางส่วน 3–4 ตัวที่เห็นในสลิปหรือแจ้งเตือน", "The 3–4 digits shown on slips or alerts"), keyboard = KeyboardType.Number) { v -> last4 = v.filter(Char::isDigit).take(4) }; Text(t("ใช้ดูว่าเงินเข้าหรือออกจากบัญชี\u200Bของ\u200Bมิว ไม่ต้องใส่เลขเต็ม", "Used to tell money in from money out. Never enter the full number."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        MoneyField(open, if (type.isLiability) t("ยอดหนี้ตั้งต้น", "Starting debt") else t("ยอดเงินตั้งต้น", "Starting balance")) { open = it }
        EmojiRow(listOf("bank", "cash", "wallet", "piggy", "card", "heart", "star", "home", "flower"), icon) { icon = it }; ColorRow(color) { color = it }
        PrimaryButton(t("บันทึก", "Save"), enabled = name.isNotBlank() && amount != null) { onSave((old ?: AccountEntity(name = "", type = type)).copy(name = name.trim(), type = type, bank = bank.takeIf { type != AccountType.CASH }, last4 = last4.ifEmpty { null }, openingSatang = (amount ?: 0) * if (type.isLiability) -1 else 1, color = color, icon = icon, archived = false)) }
        if (onDelete != null) SecondaryButton(t("ลบหรือเก็บบัญชี", "Remove or archive"), danger = true) { ask = true }
        extra()
    }
    if (ask && onDelete != null) Confirm(t("เอาบัญชีนี้ออกไหม", "Remove this account?"), t("ถ้ามีรายการอยู่ บัญชีจะถูกเก็บไว้แทนการลบ เพื่อให้ยอดเก่ายังถูกต้อง", "An account with history is archived so old totals stay correct"), t("ตกลง", "OK"), true, onDismiss = { ask = false }, onYes = onDelete)
}
