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

@Composable
fun DetailScreen(vm: MainViewModel, id: Long, back: () -> Unit, go: (String) -> Unit) {
    val w by vm.wallet.collectAsState()
    val x = w.transactions.firstOrNull { it.id == id }
    val sources by remember(id) { vm.repo.sources(id) }.collectAsState(emptyList())
    var ask by remember { mutableStateOf(false) }
    Page(t("รายละเอียด", "Details"), back, actions = {
        if (x != null) { IconButton(onClick = { go("edit/$id/EXPENSE") }) { MewIcon(R.drawable.ic_edit, t("แก้ไข", "Edit")) }; IconButton(onClick = { ask = true }) { MewIcon(R.drawable.ic_trash, t("ลบ", "Delete"), tint = MaterialTheme.colorScheme.error) } }
    }) {
        if (!w.loaded) { Skeleton(160.dp); return@Page }
        if (x == null) { EmptyState(Mood.SLEEPY, t("ไม่มีรายการนี้แล้ว", "This item is gone")); return@Page }
        MewCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val c = w.category(x.categoryId); Badge(if (x.type == TxType.TRANSFER) "🔁" else Emoji.of(c?.icon ?: "unknown"), c?.color ?: 0xFFC9B8E8.toInt(), 64.dp)
                Text(title(x, w), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(signed(x.type, x.amountSatang) + t(" บาท", " THB"), style = MaterialTheme.typography.headlineMedium.money, color = amountColor(x.type))
            }
        }
        val at = x.transactionTime.toBangkok()
        MewCard {
            listOf(
                t("ประเภท", "Type") to typeLabel(x.type), t("หมวดหมู่", "Category") to w.category(x.categoryId)?.label, (if (x.type == TxType.TRANSFER) t("จากบัญชี", "From") else t("บัญชี", "Account")) to w.account(x.accountId)?.name, t("ไปบัญชี", "To") to w.account(x.destinationAccountId)?.name,
                t("วันที่", "Date") to ThaiDates.format(at.toLocalDate(), !Lang.english), t("เวลา", "Time") to ThaiDates.formatTime(at.toLocalTime()), t("ร้านค้า", "Shop") to x.merchantName, t("ผู้โอน", "Sender") to x.senderName, t("ผู้รับ", "Receiver") to x.receiverName,
                t("หมายเหตุ", "Note") to x.description, t("เลขอ้างอิง", "Reference") to x.referenceId, t("สถานะ", "Status") to statusLabel(x.status), t("ความมั่นใจในการอ่าน", "Reading confidence") to if (x.source == TxSource.MANUAL) null else "${x.confidenceScore}%",
            ).forEach { (k, v) -> if (v != null) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) { Text(k, Modifier.weight(.42f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium); Text(v, Modifier.weight(.58f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End) } }
        }
        if (x.status != TxStatus.CONFIRMED) PrimaryButton(t("ตรวจรายการนี้", "Review this")) { go("review") }
        x.imageFile?.let { MewCard { VaultImage(vm.g.vault, it, Modifier.fillMaxWidth()); Text(t("รูปนี้ไม่ใช่หลักฐานว่าธนาคารยืนยันรายการแล้ว", "This picture does not prove the bank confirmed the payment"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        if (sources.isNotEmpty()) MewCard { Text(t("ที่มาของข้อมูล", "Where this came from"), style = MaterialTheme.typography.titleMedium); sources.forEach { s -> val d = s.seenAt.toBangkok(); Text("• ${sourceLabel(s.source)} — ${ThaiDates.format(d.toLocalDate(), !Lang.english)} ${ThaiDates.formatTime(d.toLocalTime())}", style = MaterialTheme.typography.bodyMedium) } }
    }
    if (ask) Confirm(t("ลบรายการนี้ไหม", "Delete this?"), t("ลบแล้วเอากลับมาไม่ได้นะ ยอดบัญชีจะคำนวณใหม่", "This cannot be undone. Balances will be recalculated."), t("ลบ", "Delete"), danger = true, onDismiss = { ask = false }) { ask = false; vm.act(t("ลบแล้ว", "Deleted")) { vm.repo.delete(id) }; back() }
}

/** Everything that needs Mew's eyes: unclear items, possible duplicates and possible own-account transfers. */
@Composable
fun ReviewScreen(vm: MainViewModel, back: () -> Unit, go: (String) -> Unit) {
    val w by vm.wallet.collectAsState()
    Page(t("รอตรวจ", "To review"), back) {
        if (!w.loaded) { Skeleton(140.dp); return@Page }
        if (w.waiting.isEmpty() && w.transferPairs.isEmpty()) { EmptyState(Mood.HAPPY, t("ตรวจครบแล้ว เก่งมาก ♡", "All done, great ♡")); return@Page }
        w.transferPairs.forEach { pair ->
            MewCard {
                Text(t("🔁 โอนระหว่างบัญชีตัวเองหรือเปล่า", "🔁 Is this between your own accounts?"), style = MaterialTheme.typography.titleMedium)
                Text(t("${Money.formatBaht(pair.out.amountSatang)} ออกจาก ${w.account(pair.out.accountId)?.name} และเข้า ${w.account(pair.into.accountId)?.name} ในเวลาใกล้กัน", "${Money.formatBaht(pair.out.amountSatang)} left ${w.account(pair.out.accountId)?.name} and reached ${w.account(pair.into.accountId)?.name} at about the same time"), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(t("ไม่ใช่", "No"), Modifier.weight(1f)) { vm.act { vm.repo.putSetting("nopair_${pair.out.id}_${pair.into.id}", "1") } }
                    PrimaryButton(t("ใช่ รวมเลย", "Yes, join"), Modifier.weight(1f)) { vm.act(t("รวมเป็นรายการโอนแล้ว", "Joined as a transfer"), true) { vm.repo.joinTransfer(pair.out.id, pair.into.id) } }
                }
            }
        }
        w.waiting.forEach { x ->
            MewCard {
                TxRow(x, w) { go("edit/${x.id}/EXPENSE") }
                val old = w.transactions.firstOrNull { it.id == x.duplicateOfId }
                if (x.status == TxStatus.POSSIBLE_DUPLICATE && old != null) {
                    Text(t("คล้ายกับรายการนี้ที่มีอยู่แล้ว", "Looks like this one you already have"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TxRow(old, w) { go("detail/${old.id}") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(t("คนละรายการ", "Different"), Modifier.weight(1f)) { vm.act(moneyChanged = true) { if (!vm.repo.keepBoth(x.id)) go("edit/${x.id}/EXPENSE") } }
                        PrimaryButton(t("รายการเดียวกัน", "Same one"), Modifier.weight(1f)) { vm.act(t("รวมข้อมูลแล้ว", "Merged"), true) { vm.repo.mergeDuplicate(x.id) } }
                    }
                } else {
                    val need = listOfNotNull(t("รายรับหรือรายจ่าย", "income or expense").takeIf { x.type == null }, t("บัญชี", "the account").takeIf { x.accountId == null })
                    if (need.isNotEmpty()) Text(t("ต้องเลือก: ", "Please choose: ") + need.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(t("ลบ", "Delete"), Modifier.weight(1f), danger = true) { vm.act(t("ลบแล้ว", "Deleted")) { vm.repo.delete(x.id) } }
                        if (Ledger.validate(x) == null) PrimaryButton(t("ถูกต้อง", "Correct"), Modifier.weight(1f)) { vm.act(moneyChanged = true) { vm.repo.saveReviewed(x, learn = false) } }
                        else PrimaryButton(t("เติมข้อมูล", "Fill in"), Modifier.weight(1f)) { go("edit/${x.id}/EXPENSE") }
                    }
                }
            }
        }
    }
}
