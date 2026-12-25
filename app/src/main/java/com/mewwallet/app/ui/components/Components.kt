package com.mewwallet.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mewwallet.app.R
import com.mewwallet.app.data.entity.CategoryEntity
import com.mewwallet.app.data.entity.TransactionEntity
import com.mewwallet.app.data.repository.Wallet
import com.mewwallet.app.domain.model.*
import com.mewwallet.app.domain.usecase.Mood
import com.mewwallet.app.ui.mascot.MewCat
import com.mewwallet.app.ui.theme.Lang
import com.mewwallet.app.ui.theme.LocalExtra
import com.mewwallet.app.ui.theme.money
import com.mewwallet.app.ui.theme.t
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@Composable
fun MewIcon(@DrawableRes id: Int, label: String?, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface, size: Dp = 24.dp) =
    Icon(painterResource(id), contentDescription = label, modifier = modifier.size(size), tint = tint)

@Composable
fun MewCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth().shadow(6.dp, MaterialTheme.shapes.large, ambientColor = Color(0x22926070), spotColor = Color(0x33926070))
    Card(modifier = m, shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column((if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).fillMaxWidth().padding(padding).animateContentSize(), content = content)
    }
}

@Composable
fun SectionTitle(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

/** Standard inner page: back arrow, title and a scrolling column capped at a readable width. */
@Composable
fun Page(title: String, back: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}, bottom: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    PageFrame(title, back, actions, bottom) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        }
    }
}

@Composable
fun PageFrame(title: String, back: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}, bottom: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(Modifier.fillMaxWidth().statusBars().heightIn(min = 60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (back != null) IconButton(onClick = back) { MewIcon(R.drawable.ic_back, t("ย้อนกลับ", "Back")) } else Spacer(Modifier.size(10.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                actions()
            }
        },
        bottomBar = bottom, content = content,
    )
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(20.dp)) { Text(text, style = MaterialTheme.typography.titleMedium) }

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(20.dp),
        colors = if (danger) ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error) else ButtonDefaults.outlinedButtonColors()) { Text(text, textAlign = TextAlign.Center) }

@Composable
fun EmptyState(mood: Mood, title: String, body: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MewCat(mood, 128.dp, breathe = true)
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) Button(onClick = onAction, shape = RoundedCornerShape(18.dp)) { Text(action) }
    }
}

@Composable
fun Skeleton(height: Dp) = Box(Modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceVariant))

@Composable
fun ProgressLine(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val v by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "progress")
    Box(modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) { Box(Modifier.fillMaxWidth(v).fillMaxHeight().clip(CircleShape).background(color)) }
}

@Composable
fun <T> Chips(items: List<T>, selected: T?, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { FilterChip(selected = it == selected, onClick = { onSelect(it) }, label = { Text(label(it)) }, shape = RoundedCornerShape(16.dp)) }
    }
}

@Composable
fun SwitchRow(title: String, body: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (body != null) Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun LinkRow(emoji: String, title: String, value: String? = null, danger: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 20.sp, modifier = Modifier.padding(end = 12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MewIcon(R.drawable.ic_next, null, tint = MaterialTheme.colorScheme.outline, size = 20.dp)
    }
}

@Composable
fun Field(value: String, label: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, error: Boolean = false, lines: Int = 1, onChange: (String) -> Unit) =
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, modifier = modifier.fillMaxWidth(), isError = error, singleLine = lines == 1, maxLines = lines,
        shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = keyboard))

@Composable
fun MoneyField(value: String, label: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) =
    Field(value, label, modifier, KeyboardType.Decimal, error = value.isNotEmpty() && Money.parse(value) == null) { v -> if (v.length <= 15 && v.all { it.isDigit() || it in ".,-" }) onChange(v) }

@Composable
fun Confirm(title: String, body: String, yes: String, danger: Boolean = false, no: String = t("ยกเลิก", "Cancel"), onDismiss: () -> Unit, onYes: () -> Unit) =
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(body) },
        confirmButton = { TextButton(onClick = onYes) { Text(yes, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(no) } })

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDate(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val s = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(onDismissRequest = onDismiss, confirmButton = {
        TextButton(onClick = { s.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }; onDismiss() }) { Text(t("ตกลง", "OK")) }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text(t("ยกเลิก", "Cancel")) } }) { DatePicker(state = s) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickTime(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val s = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(onDismissRequest = onDismiss, confirmButton = { TextButton(onClick = { onPick(LocalTime.of(s.hour, s.minute)); onDismiss() }) { Text(t("ตกลง", "OK")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("ยกเลิก", "Cancel")) } }, text = { TimePicker(state = s) })
}

object Emoji {
    val category = linkedMapOf(
        "food" to "🍚", "drink" to "🧋", "cafe" to "☕", "transport" to "🚆", "fuel" to "⛽", "shopping" to "🛍️", "clothes" to "👗", "cosmetics" to "💄", "beauty" to "💅", "health" to "🩺", "home" to "🏠", "water" to "🚿",
        "electric" to "💡", "internet" to "🌐", "phone" to "📱", "education" to "📚", "entertainment" to "🎬", "travel" to "✈️", "pets" to "🐾", "gift" to "🎁", "insurance" to "☂️", "fee" to "🧾", "other" to "✨", "unknown" to "❔",
        "salary" to "💼", "side" to "🌱", "wage" to "🛠️", "refund" to "↩️", "transfer" to "📥", "interest" to "📈", "heart" to "💗", "baby" to "🧸", "flower" to "🌷", "game" to "🎮", "music" to "🎧", "sport" to "🏸",
        "wallet" to "👛", "bank" to "🏦", "cash" to "💵", "card" to "💳", "piggy" to "🐷", "sea" to "🏖️", "star" to "⭐", "cake" to "🎂", "shield" to "🛟", "car" to "🚗",
    )
    fun of(key: String?) = category[key] ?: "✨"
}

val Palette = listOf(0xFFE9A0B9, 0xFFD96B80, 0xFF92536D, 0xFFA8D5BA, 0xFF5FB58A, 0xFFC9B8E8, 0xFFA48BD8, 0xFFE8B65B, 0xFFE58A7B, 0xFF7FB8D6, 0xFF8FA8DC, 0xFFB98B73).map { it.toInt() }

@Composable
fun ColorRow(selected: Int, onSelect: (Int) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Palette.forEachIndexed { i, c ->
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color(c)).clickable(role = Role.RadioButton, onClickLabel = t("สีที่ ${i + 1}", "Colour ${i + 1}")) { onSelect(c) }, contentAlignment = Alignment.Center) {
            if (c == selected) MewIcon(R.drawable.ic_check, t("เลือกอยู่", "Selected"), tint = Color.White)
        }
    }
}

@Composable
fun EmojiRow(keys: List<String>, selected: String, onSelect: (String) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    keys.forEach { k -> Box(Modifier.size(48.dp).clip(CircleShape).background(if (k == selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant).clickable(role = Role.RadioButton) { onSelect(k) }, contentAlignment = Alignment.Center) { Text(Emoji.of(k), fontSize = 22.sp) } }
}

@Composable
fun Badge(emoji: String, color: Int, size: Dp = 46.dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * .36f)).background(Color(color).copy(alpha = .28f)), contentAlignment = Alignment.Center) { Text(emoji, fontSize = (size.value * .46f).sp) }

val CategoryEntity.label: String get() = if (Lang.english) nameEn.ifBlank { name } else name
fun typeLabel(x: TxType?) = when (x) { TxType.INCOME -> t("รายรับ", "Income"); TxType.EXPENSE -> t("รายจ่าย", "Expense"); TxType.TRANSFER -> t("โอนระหว่างบัญชี", "Transfer"); null -> t("ยังไม่ทราบทิศทาง", "Direction unknown") }
fun sourceLabel(x: TxSource) = when (x) { TxSource.MANUAL -> t("จดเอง", "Manual"); TxSource.BANK_NOTIFICATION -> t("แจ้งเตือนธนาคาร", "Bank alert"); TxSource.SLIP -> t("สลิป", "Slip"); TxSource.STATEMENT -> t("รายการเดินบัญชี", "Statement"); TxSource.RECURRING -> t("รายจ่ายประจำ", "Recurring") }
fun statusLabel(x: TxStatus) = when (x) { TxStatus.CONFIRMED -> t("ยืนยันแล้ว", "Confirmed"); TxStatus.PENDING_REVIEW -> t("รอตรวจ", "To review"); TxStatus.POSSIBLE_DUPLICATE -> t("อาจซ้ำ", "Possible duplicate") }
fun accountTypeLabel(x: AccountType) = when (x) { AccountType.BANK -> t("บัญชีธนาคาร", "Bank"); AccountType.CASH -> t("เงินสด", "Cash"); AccountType.E_WALLET -> "E-Wallet"; AccountType.SAVINGS -> t("ออมทรัพย์", "Savings"); AccountType.CREDIT_CARD -> t("บัตรเครดิต", "Credit card") }
fun bankLabel(b: Bank) = if (Lang.english) b.english else b.thai
fun dateLabel(d: LocalDate, today: LocalDate = LocalDate.now(BANGKOK)) = when (d) { today -> t("วันนี้", "Today"); today.minusDays(1) -> t("เมื่อวาน", "Yesterday"); else -> ThaiDates.format(d, !Lang.english) }
/** On a slip the memo says what it was for, which is more useful than the name of the receiver. */
fun title(x: TransactionEntity, w: Wallet): String = x.merchantName ?: x.description.takeIf { x.source == TxSource.SLIP } ?: (if (x.type == TxType.INCOME) x.senderName else x.receiverName) ?: x.description ?: (if (x.type == TxType.TRANSFER) typeLabel(x.type) else w.category(x.categoryId)?.label) ?: typeLabel(x.type)

@Composable
fun amountColor(type: TxType?): Color = when (type) { TxType.INCOME -> LocalExtra.current.incomeText; TxType.EXPENSE -> LocalExtra.current.expenseText; else -> MaterialTheme.colorScheme.onSurface }
fun signed(type: TxType?, v: Long) = (when (type) { TxType.INCOME -> "+"; TxType.EXPENSE -> "−"; else -> "" }) + Money.format(v)

@Composable
fun TxRow(x: TransactionEntity, w: Wallet, hide: Boolean = false, onClick: () -> Unit) {
    val c = w.category(x.categoryId)
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (x.type == TxType.TRANSFER) Badge("🔁", 0xFFC9B8E8.toInt()) else Badge(Emoji.of(c?.icon ?: "unknown"), c?.color ?: 0xFFC9BCC3.toInt())
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title(x, w), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val acc = if (x.type == TxType.TRANSFER) "${w.account(x.accountId)?.name ?: "?"} → ${w.account(x.destinationAccountId)?.name ?: "?"}" else w.account(x.accountId)?.name
            Text(listOfNotNull(ThaiDates.formatTime(x.transactionTime.toBangkok().toLocalTime()), acc, statusLabel(x.status).takeIf { x.status != TxStatus.CONFIRMED }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(if (hide) "••••" else signed(x.type, x.amountSatang), style = MaterialTheme.typography.titleMedium.money, fontWeight = FontWeight.Bold, color = amountColor(x.type))
    }
}

@Composable
fun Notice(text: String, emoji: String = "💡") = Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
    Row(Modifier.padding(14.dp)) { Text(emoji, modifier = Modifier.padding(end = 10.dp)); Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}
