package com.mewwallet.app.ui.budgets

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

@Composable
fun BudgetLine(b: BudgetState, w: Wallet, hide: Boolean) {
    val c = w.category(b.budget.categoryId); val x = LocalExtra.current
    Column(Modifier.padding(vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row { Text(if (b.budget.categoryId == null) "👛 " + t("งบรวมเดือนนี้", "Whole month") else Emoji.of(c?.icon) + " " + c?.label.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall); Text("${b.percent}%", style = MaterialTheme.typography.titleSmall.money) }
        ProgressLine(b.percent / 100f, when { b.percent >= 100 -> x.expense; b.percent >= 80 -> x.warning; else -> x.income })
        Text(if (hide) "••••" else t("ใช้ไป ${Money.format(b.spent)} จาก ${Money.format(b.budget.limitSatang)} · ", "${Money.format(b.spent)} of ${Money.format(b.budget.limitSatang)} · ") + if (b.remaining >= 0) t("เหลือ ${Money.format(b.remaining)}", "${Money.format(b.remaining)} left") else t("เกินมา ${Money.format(-b.remaining)}", "${Money.format(-b.remaining)} over"), style = MaterialTheme.typography.bodySmall.money, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BudgetsScreen(vm: MainViewModel, back: () -> Unit) {
    val w by vm.wallet.collectAsState(); val today = LocalDate.now(BANGKOK)
    var edit by remember { mutableStateOf<BudgetEntity?>(null) }
    Page(t("งบประมาณ", "Budgets"), back) {
        val list = w.budgetStates(YearMonth.from(today)); val left = Budgets.daysLeft(today)
        Notice(t("เดือนนี้เหลืออีก $left วัน (นับวันนี้ด้วย)", "$left day(s) left this month, today included"), "🗓️")
        if (w.loaded && list.isEmpty()) EmptyState(Mood.ENCOURAGING, t("ยังไม่ได้ตั้งงบ", "No budget yet"), t("เริ่มจากงบรวมเดือนนี้ก่อนก็ได้นะ", "The whole-month budget is a good start"))
        list.forEach { b -> MewCard(onClick = { edit = b.budget }) { BudgetLine(b, w, false); if (b.remaining > 0) Text(t("ใช้ได้เฉลี่ยวันละ ${Money.formatBaht(b.remaining / left)}", "About ${Money.formatBaht(b.remaining / left)} a day"), style = MaterialTheme.typography.bodySmall) } }
        PrimaryButton(t("เพิ่มงบ", "Add budget")) { edit = BudgetEntity(limitSatang = 0) }
    }
    edit?.let { b ->
        var cat by remember(b) { mutableStateOf(b.categoryId) }; var amount by remember(b) { mutableStateOf(if (b.limitSatang > 0) Money.plain(b.limitSatang) else "") }; var th by remember(b) { mutableStateOf(b.thresholds) }
        AlertDialog(onDismissRequest = { edit = null }, title = { Text(t("งบรายเดือน", "Monthly budget")) }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (b.id == 0L) Chips(listOf<CategoryEntity?>(null) + w.categories.filter { it.type == TxType.EXPENSE && !it.hidden }, w.category(cat), { if (it == null) t("👛 รวมทั้งเดือน", "👛 Whole month") else Emoji.of(it.icon) + " " + it.label }) { cat = it?.id }
                MoneyField(amount, t("จำนวนเงิน (บาท)", "Amount (THB)")) { amount = it }
                Field(th, t("แจ้งเตือนเมื่อถึง % (คั่นด้วย ,)", "Alert at % (comma separated)")) { th = it }
            }
        }, confirmButton = { TextButton(enabled = (Money.parse(amount) ?: 0) > 0, onClick = { val v = b.copy(categoryId = cat, limitSatang = Money.parse(amount) ?: 0, thresholds = Budgets.parseThresholds(th).ifEmpty { listOf(50, 80, 100) }.joinToString(",")); edit = null; vm.act(t("บันทึกงบแล้ว", "Budget saved"), true) { vm.repo.saveBudget(v) } }) { Text(t("บันทึก", "Save")) } },
            dismissButton = { Row { if (b.id != 0L) TextButton(onClick = { edit = null; vm.act(t("ลบงบแล้ว", "Budget removed")) { vm.repo.deleteBudget(b) } }) { Text(t("ลบ", "Delete"), color = MaterialTheme.colorScheme.error) }; TextButton(onClick = { edit = null }) { Text(t("ยกเลิก", "Cancel")) } } })
    }
}
