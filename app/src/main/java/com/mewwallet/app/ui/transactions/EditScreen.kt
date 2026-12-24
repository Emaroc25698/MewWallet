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
import android.app.Application
import androidx.lifecycle.AndroidViewModel

/** Holds the form across rotation. */
class EditViewModel(app: Application) : AndroidViewModel(app) { var form by mutableStateOf<TxForm?>(null) }

@Composable
fun EditScreen(vm: MainViewModel, evm: EditViewModel, id: Long, type: TxType, back: () -> Unit, addAccount: () -> Unit) {
    val w by vm.wallet.collectAsState()
    LaunchedEffect(w.loaded, id) {
        if (evm.form == null && w.loaded) {
            val old = if (id != 0L) vm.repo.transaction(id) else null
            evm.form = TxForm(old ?: TransactionEntity(type = type, amountSatang = 0, accountId = w.accounts.filter { !it.archived }.let { a -> a.firstOrNull { it.id.toString() == w.settings["last_account"] } ?: a.firstOrNull() }?.id, transactionTime = System.currentTimeMillis()))
        }
    }
    val form = evm.form
    var clash by remember { mutableStateOf<TransactionEntity?>(null) }
    var saved by remember { mutableStateOf<TxType?>(null) }
    var working by remember { mutableStateOf(false) }

    fun save(force: Boolean) {
        val f = form ?: return
        f.problem()?.let { vm.say(it); return }
        if (working) return
        working = true
        vm.act(moneyChanged = true) {
            try {
                val x = f.build()
                if (!force && x.id == 0L) when (val d = vm.repo.findDuplicate(x, null)) { is DuplicateResult.Possible -> { clash = d.existing; return@act }; is DuplicateResult.Same -> { clash = d.existing; return@act }; DuplicateResult.Distinct -> Unit }
                vm.repo.saveReviewed(x, learn = f.categoryTouched, feeSatang = if (x.type == TxType.TRANSFER && x.id == 0L) f.feeSatang else 0)
                vm.repo.putSetting("last_account", x.accountId.toString())
                saved = x.type
            } finally { working = false }
        }
    }

    Page(if (id == 0L) t("เพิ่มรายการ", "Add") else t("แก้ไขรายการ", "Edit"), back, bottom = {
        if (form != null && w.accounts.any { !it.archived }) Box(Modifier.background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp)) { PrimaryButton(t("บันทึก", "Save"), enabled = !working) { save(false) } }
    }) {
        if (w.loaded && w.accounts.none { !it.archived }) { EmptyState(Mood.ENCOURAGING, t("สร้างบัญชีแรกก่อนนะ", "Create your first account"), t("เช่น เงินสด หรือบัญชีธนาคารที่ใช้บ่อย", "For example cash, or the bank account you use most"), t("เพิ่มบัญชี", "Add account"), addAccount); return@Page }
        if (form == null) { Skeleton(120.dp); Skeleton(240.dp); return@Page }
        SuggestCategory(form, vm)
        TypePicker(form)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("฿" + pretty(form.amount), style = MaterialTheme.typography.displaySmall.money, color = amountColor(form.type), maxLines = 1)
        }
        Keypad(form.amount) { form.amount = it }
        TxDetails(form, w, vm, imageRow = true)
    }
    clash?.let { c -> Confirm(t("รายการนี้อาจซ้ำนะ", "This may be a duplicate"), t("มีรายการ ${Money.formatBaht(c.amountSatang)} เมื่อ ${dateLabel(c.transactionTime.toBangkok().toLocalDate())} ${ThaiDates.formatTime(c.transactionTime.toBangkok().toLocalTime())} (${sourceLabel(c.source)}) อยู่แล้ว ถ้าเป็นคนละรายการ บันทึกเพิ่มได้เลย",
        "There is already ${Money.formatBaht(c.amountSatang)} on ${dateLabel(c.transactionTime.toBangkok().toLocalDate())} (${sourceLabel(c.source)}). If this is a different payment, save it too."), t("คนละรายการ บันทึกเลย", "It's different, save"), onDismiss = { clash = null }) { clash = null; save(true) } }
    saved?.let { SavedDialog(it, back) }
}

private fun pretty(s: String): String { if (s.isEmpty()) return "0"; val whole = s.substringBefore('.').ifEmpty { "0" }; val g = whole.reversed().chunked(3).joinToString(",").reversed(); return if ('.' in s) g + "." + s.substringAfter('.') else g }

/** Short success moment; closes by itself. */
@Composable
fun SavedDialog(type: TxType?, done: () -> Unit) {
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(1100); done() }
    AlertDialog(onDismissRequest = done, confirmButton = {}, text = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PopCat(when (type) { TxType.INCOME -> Mood.HAPPY; TxType.EXPENSE -> Mood.SHOPPING; else -> Mood.SAVING }, 150.dp)
            Text(t("บันทึกแล้วนะ ♡", "Saved ♡"), style = MaterialTheme.typography.titleLarge)
        }
    })
}
