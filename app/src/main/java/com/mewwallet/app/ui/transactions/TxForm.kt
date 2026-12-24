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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.mewwallet.app.security.ImageVault
import com.mewwallet.app.service.ocr.ImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Editable copy of one transaction. Lives in a ViewModel, so rotation does not lose typing. */
class TxForm(val base: TransactionEntity, fee: Long = 0) {
    var type by mutableStateOf(base.type)
    var amount by mutableStateOf(if (base.amountSatang > 0) Money.plain(base.amountSatang).removeSuffix(".00") else "")
    var account by mutableStateOf(base.accountId)
    var destination by mutableStateOf(base.destinationAccountId)
    var category by mutableStateOf(base.categoryId)
    /** False until Mew picks one herself, so suggestions may still update it. */
    var categoryTouched by mutableStateOf(base.id != 0L && base.categoryId != null)
    var date by mutableStateOf(base.transactionTime.toBangkok().toLocalDate())
    var time by mutableStateOf(base.transactionTime.toBangkok().toLocalTime())
    var merchant by mutableStateOf(base.merchantName.orEmpty())
    var note by mutableStateOf(base.description.orEmpty())
    var fee by mutableStateOf(if (fee > 0) Money.plain(fee) else "")
    var image by mutableStateOf(base.imageFile)

    val feeSatang get() = Money.parse(fee) ?: 0
    fun build(): TransactionEntity = base.copy(
        type = type, amountSatang = Money.parse(amount) ?: 0, accountId = account, destinationAccountId = destination.takeIf { type == TxType.TRANSFER }, categoryId = category.takeIf { type != TxType.TRANSFER },
        transactionTime = date.atTime(time).toMillis(), merchantName = merchant.trim().ifEmpty { null }, description = note.trim().ifEmpty { null }, imageFile = image,
    )
    fun problem(): String? = when (Ledger.validate(build())) {
        null -> if (fee.isNotEmpty() && Money.parse(fee) == null) t("ค่าธรรมเนียมไม่ถูกต้อง", "The fee is not valid") else null
        "amount" -> t("ใส่จำนวนเงินก่อนนะ", "Enter an amount first"); "type" -> t("เลือกว่าเป็นรายรับหรือรายจ่ายก่อนนะ", "Choose income or expense first")
        "account" -> t("เลือกบัญชีก่อนนะ", "Choose an account first"); else -> t("เลือกบัญชีปลายทางที่ไม่ใช่บัญชีเดียวกัน", "Choose a different destination account")
    }
}

@Composable
fun TypePicker(form: TxForm) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(5.dp)) {
    TxType.entries.forEach { x ->
        val on = form.type == x
        Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) MaterialTheme.colorScheme.surface else Color.Transparent).clickable { if (!on) { form.type = x; form.category = null; form.categoryTouched = false } }.heightIn(min = 48.dp).padding(6.dp), contentAlignment = Alignment.Center) {
            Text(when (x) { TxType.INCOME -> t("＋ รายรับ", "+ Income"); TxType.EXPENSE -> t("− รายจ่าย", "− Expense"); TxType.TRANSFER -> t("⇄ โอนบัญชี", "⇄ Transfer") }, color = if (on) amountColor(x) else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp)
        }
    }
}

@Composable
fun AccountPicker(label: String, w: Wallet, selected: Long?, onSelect: (Long) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(label, style = MaterialTheme.typography.titleSmall)
    val shown = w.accounts.filter { !it.archived || it.id == selected }
    Chips(shown, w.account(selected), { Emoji.of(it.icon) + " " + it.name }) { onSelect(it.id) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryPicker(w: Wallet, type: TxType, selected: Long?, onSelect: (Long) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    val list = w.categories.filter { it.type == type && (!it.hidden || it.id == selected) }
    val shown = if (all) list else (list.take(8) + listOfNotNull(w.category(selected))).distinctBy { it.id }
    Text(t("หมวดหมู่", "Category"), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { c -> FilterChip(selected = c.id == selected, onClick = { onSelect(c.id) }, label = { Text(Emoji.of(c.icon) + " " + c.label) }, shape = RoundedCornerShape(16.dp)) }
        if (list.size > shown.size || all) TextButton(onClick = { all = !all }) { Text(if (all) t("ย่อ", "Less") else t("ดูทั้งหมด", "Show all")) }
    }
}

/** Fields below the amount: shared by manual entry, slip review and pending review. */
@Composable
fun TxDetails(form: TxForm, w: Wallet, vm: MainViewModel, imageRow: Boolean) {
    var pickDate by remember { mutableStateOf(false) }; var pickTime by remember { mutableStateOf(false) }
    AccountPicker(if (form.type == TxType.TRANSFER) t("จากบัญชี", "From account") else t("บัญชี", "Account"), w, form.account) { form.account = it }
    if (form.type == TxType.TRANSFER) {
        AccountPicker(t("ไปบัญชี", "To account"), w, form.destination) { form.destination = it }
        if (w.account(form.destination)?.type == AccountType.CREDIT_CARD) Notice(t("ชำระบัตรเครดิตนับเป็นการโอน ไม่นับรายจ่ายซ้ำ", "Paying a card counts as a transfer, so nothing is counted twice"), "💳")
        if (form.base.id == 0L) MoneyField(form.fee, t("ค่าธรรมเนียม (ถ้ามี)", "Fee (optional)")) { form.fee = it }
    } else form.type?.let { type -> CategoryPicker(w, type, form.category) { form.category = it; form.categoryTouched = true } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton("📅 " + dateLabel(form.date), Modifier.weight(1.3f)) { pickDate = true }
        SecondaryButton("🕘 " + ThaiDates.formatTime(form.time), Modifier.weight(1f)) { pickTime = true }
    }
    if (form.type != TxType.TRANSFER) Field(form.merchant, if (form.type == TxType.INCOME) t("ได้รับจาก", "Received from") else t("ร้านค้า / ผู้รับ", "Shop / payee")) { form.merchant = it }
    Field(form.note, t("หมายเหตุ", "Note"), lines = 3) { form.note = it }
    if (imageRow) {
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.act { form.image = vm.storeImage(uri) } }
        form.image?.let { VaultImage(vm.g.vault, it, Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(MaterialTheme.shapes.medium)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(if (form.image == null) t("📎 แนบรูป", "📎 Attach picture") else t("เปลี่ยนรูป", "Change picture"), Modifier.weight(1f)) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            if (form.image != null) SecondaryButton(t("เอารูปออก", "Remove"), Modifier.weight(1f), danger = true) { form.image = null }
        }
    }
    if (pickDate) PickDate(form.date, { pickDate = false }) { form.date = it }
    if (pickTime) PickTime(form.time, { pickTime = false }) { form.time = it }
}

/** Suggests a category while Mew types, until she chooses one. */
@Composable
fun SuggestCategory(form: TxForm, vm: MainViewModel) = LaunchedEffect(form.type, form.merchant, form.note) {
    val type = form.type ?: return@LaunchedEffect
    if (form.categoryTouched || type == TxType.TRANSFER) return@LaunchedEffect
    kotlinx.coroutines.delay(250)
    form.category = vm.repo.suggestCategory(type, form.merchant, form.note, if (type == TxType.EXPENSE) form.base.receiverName else form.base.senderName)?.id
}

@Composable
fun VaultImage(vault: ImageVault, name: String, modifier: Modifier = Modifier, crop: Boolean = false) {
    val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, name) { value = withContext(Dispatchers.IO) { runCatching { vault.load(name)?.let { ImageLoader.decode(it, 1200).asImageBitmap() } }.getOrNull() } }
    bmp?.let { Image(it, contentDescription = t("รูปที่แนบไว้", "Attached picture"), modifier = modifier, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit) }
}

@Composable
fun Keypad(value: String, onChange: (String) -> Unit) {
    fun press(k: String) {
        val n = when {
            k == "<" -> value.dropLast(1)
            k == "." -> if ('.' in value) value else value.ifEmpty { "0" } + "."
            value == "0" -> k
            '.' in value && value.substringAfter('.').length >= 2 -> value
            value.substringBefore('.').length >= 9 && '.' !in value -> value
            else -> value + k
        }
        onChange(n)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("123", "456", "789", ".0<").forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { row.forEach { k ->
            Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).clickable { press(k.toString()) }, contentAlignment = Alignment.Center) {
                if (k == '<') MewIcon(R.drawable.ic_backspace, t("ลบหนึ่งตัว", "Delete digit")) else Text(k.toString(), style = MaterialTheme.typography.headlineSmall)
            }
        } } }
    }
}
