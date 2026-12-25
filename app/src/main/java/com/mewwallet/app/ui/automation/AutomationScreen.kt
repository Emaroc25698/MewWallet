package com.mewwallet.app.ui.automation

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
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mewwallet.app.service.notification.InstalledApp
import com.mewwallet.app.service.notification.NotificationAccess
import com.mewwallet.app.service.parser.ParserRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun support(s: ParserSupport) = when (s) { ParserSupport.TESTED -> t("ผ่านการทดสอบแล้ว", "Tested"); ParserSupport.EXPERIMENTAL -> t("ทดลอง (Experimental)", "Experimental"); ParserSupport.NOT_SUPPORTED -> t("ยังไม่รองรับ", "Not supported"); ParserSupport.NEEDS_SAMPLES -> t("ต้องการตัวอย่างจริงเพิ่ม", "Needs real samples") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutomationScreen(vm: MainViewModel, back: () -> Unit, go: (String) -> Unit) {
    val p by vm.prefs.collectAsState(); val w by vm.wallet.collectAsState(); val c = LocalContext.current; val events by remember { vm.repo.recentEvents }.collectAsState(emptyList())
    var granted by remember { mutableStateOf(NotificationAccess.granted(c)) }; LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = NotificationAccess.granted(c) }
    var choosing by remember { mutableStateOf(false) }; var others by remember { mutableStateOf(false) }; var explain by remember { mutableStateOf(false) }; var bankFor by remember { mutableStateOf<InstalledApp?>(null) }
    val apps by produceState<List<InstalledApp>>(emptyList()) { value = withContext(Dispatchers.IO) { NotificationAccess.installedApps(c) } }
    fun open(i: Intent) { try { c.startActivity(i) } catch (_: ActivityNotFoundException) { vm.say(t("เปิดหน้าตั้งค่านี้ไม่ได้ในเครื่องนี้", "This phone cannot open that settings page")) } }
    Page(t("ศูนย์ระบบอัตโนมัติ", "Automation"), back) {
        MewCard {
            Text(t("สิทธิ์อ่านการแจ้งเตือน: ", "Notification access: ") + if (granted) t("เปิดแล้ว ✓", "on ✓") else t("ยังไม่เปิด", "off"), style = MaterialTheme.typography.titleMedium)
            Text(t("อ่านเฉพาะแอปธนาคารที่มิวเลือกด้านล่าง ประมวลผลในเครื่องนี้ ข้ามข้อความที่มี OTP หรือรหัสผ่านทันที", "Only the bank apps you pick below are read, on this phone. Anything with an OTP or password is skipped."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp)); SecondaryButton(if (granted) t("จัดการสิทธิ์", "Manage access") else t("เปิดสิทธิ์", "Turn on access")) { if (granted) open(NotificationAccess.settingsIntent()) else explain = true }
        }
        MewCard {
            SwitchRow(t("อ่านแจ้งเตือนธนาคาร", "Read bank alerts"), checked = p.readNotifications) { v -> vm.setPrefs { it.copy(readNotifications = v) } }
            SwitchRow(t("บันทึกอัตโนมัติ (Auto Save)", "Auto Save"), t("เฉพาะรายการที่อ่านได้ชัดและรู้บัญชี ที่เหลือรอตรวจ", "Only clear items with a known account. The rest wait for review."), p.autoSave, enabled = p.readNotifications) { v -> vm.setPrefs { it.copy(autoSave = v) } }
            SwitchRow(t("อ่านตัวหนังสือในสลิป (OCR)", "Read text on slips (OCR)"), t("ปิดแล้วจะอ่านเฉพาะ QR", "When off, only the QR is read"), p.ocr) { v -> vm.setPrefs { it.copy(ocr = v) } }
        }
        SectionTitle(t("แอปธนาคารที่อนุญาต", "Allowed bank apps"), t("เลือกแอป", "Choose")) { others = false; choosing = true }
        if (p.bankApps.isEmpty()) Notice(t("ยังไม่ได้เลือกแอป กด “เลือกแอป” แล้วเลือกแอปธนาคารที่ติดตั้งในเครื่องนี้", "None yet. Press Choose and pick the bank apps on this phone."), "🏦")
        else MewCard { p.bankApps.forEach { (pkg, bank) -> Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(apps.firstOrNull { it.packageName == pkg }?.label ?: pkg, style = MaterialTheme.typography.titleMedium); Text(bankLabel(bank) + " · " + support(ParserRegistry.forBank(bank).support), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; IconButton(onClick = { vm.setPrefs { it.copy(bankApps = it.bankApps - pkg) } }) { MewIcon(R.drawable.ic_close, t("เอาออก", "Remove")) } } } }
        MewCard {
            Text(t("สถานะล่าสุด", "Latest"), style = MaterialTheme.typography.titleMedium); val last = events.firstOrNull { it.outcome != EventOutcome.UNREADABLE }?.postedAt?.toBangkok()
            Text(if (last == null) t("ยังไม่เคยตรวจพบธุรกรรม", "No transaction detected yet") else t("ตรวจพบล่าสุด ", "Last detected ") + dateLabel(last.toLocalDate()) + " " + ThaiDates.formatTime(last.toLocalTime()), style = MaterialTheme.typography.bodyMedium)
            LinkRow("🔎", t("รอตรวจ", "To review"), "${w.waiting.count { it.status == TxStatus.PENDING_REVIEW }}") { go("review") }; LinkRow("👯", t("อาจซ้ำ", "Possible duplicates"), "${w.waiting.count { it.status == TxStatus.POSSIBLE_DUPLICATE }}") { go("review") }
        }
        MewCard { Text(t("สถานะตัวอ่านของแต่ละธนาคาร", "Reader status by bank"), style = MaterialTheme.typography.titleMedium); ParserRegistry.all.forEach { x -> Row(Modifier.padding(vertical = 4.dp)) { Text(bankLabel(x.bank), Modifier.weight(1f)); Text(support(x.support), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            Text(t("ยังไม่มีธนาคารไหนทดสอบกับข้อความจริง ตอนนี้ใช้คำทั่วไปอย่าง “เงินเข้า” “โอนออก” ในการอ่าน", "No bank has been tested with real alerts yet. Common words such as “money in” are used for now."), style = MaterialTheme.typography.bodySmall) }
        MewCard {
            SwitchRow(t("โหมดเก็บตัวอย่าง", "Sample mode"), t("เก็บข้อความแจ้งเตือนแบบปิดตัวเลขและชื่อไว้ในเครื่อง เพื่อใช้ปรับตัวอ่านให้แม่นขึ้น", "Keeps alerts on this phone with digits and names masked, to improve the reader"), p.keepSamples) { v -> vm.setPrefs { it.copy(keepSamples = v) }; if (!v) vm.act { vm.repo.clearSamples() } }
            val samples = events.mapNotNull { e -> e.maskedSample?.let { e.bank + ": " + it } }.distinct()
            if (samples.isNotEmpty()) { samples.take(5).forEach { Text(it, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodySmall) }; SecondaryButton(t("คัดลอกตัวอย่าง (ตรวจว่าไม่มีข้อมูลส่วนตัวก่อนส่ง)", "Copy samples (check for private details first)")) { (c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("MewWallet samples", samples.joinToString("\n---\n"))); vm.say(t("คัดลอกแล้ว", "Copied")) } }
        }
        Notice(t("แอปอาจพลาดบางรายการได้ เช่น ธนาคารไม่ส่งแจ้งเตือน หรือมือถือปิดแอปเพื่อประหยัดแบต ถ้าเงียบผิดปกติ ลองยกเว้น MewWallet จากโหมดประหยัดแบต", "Some items can be missed, for example when the bank sends no alert or the phone stops the app to save battery."))
    }
    if (explain) Confirm(t("เปิดสิทธิ์อ่านการแจ้งเตือน", "Turn on notification access"), t("หน้าถัดไปให้เลือก MewWallet แล้วเปิดสวิตช์\n\nถ้าสวิตช์กดไม่ได้และขึ้นว่า “การตั้งค่าที่จำกัด” ให้ไปที่ข้อมูลแอป MewWallet > เมนู ⋮ > อนุญาตการตั้งค่าที่จำกัด แล้วกลับมาเปิดอีกครั้ง", "Choose MewWallet on the next page and turn it on.\n\nIf it is greyed out as a “restricted setting”, open MewWallet's app info > ⋮ > Allow restricted settings, then try again."), t("ไปหน้าตั้งค่า", "Open settings"), no = t("เปิดข้อมูลแอป", "App info"), onDismiss = { explain = false; if (!granted) open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null))) }) { explain = false; open(NotificationAccess.settingsIntent()) }
    if (choosing) ModalBottomSheet(onDismissRequest = { choosing = false }) { LazyColumn(Modifier.padding(horizontal = 20.dp)) {
        item { Text(t("เลือกแอปธนาคารในเครื่องนี้", "Pick bank apps on this phone"), style = MaterialTheme.typography.titleLarge) }
        val banks = apps.filter { it.suggested != null || it.packageName in p.bankApps }
        if (banks.isEmpty()) item { EmptyState(Mood.SLEEPY, t("ไม่พบแอปธนาคารในเครื่องนี้", "No bank apps found on this phone")) }
        items(if (others) banks + (apps - banks.toSet()) else banks, key = { it.packageName }) { a -> val on = a.packageName in p.bankApps; Row(Modifier.fillMaxWidth().clickable { if (on) vm.setPrefs { it.copy(bankApps = it.bankApps - a.packageName) } else if (a.suggested != null) vm.setPrefs { it.copy(bankApps = it.bankApps + (a.packageName to a.suggested)) } else bankFor = a }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(a.label, style = MaterialTheme.typography.titleMedium); (p.bankApps[a.packageName] ?: a.suggested)?.let { Text(bankLabel(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }; Checkbox(checked = on, onCheckedChange = null) } }
        if (!others) item { TextButton(onClick = { others = true }) { Text(t("ไม่เจอแอปธนาคารของคุณ?", "Can't find your bank app?")) } }
        item { Spacer(Modifier.height(40.dp)) }
    } }
    bankFor?.let { a -> AlertDialog(onDismissRequest = { bankFor = null }, title = { Text(t("${a.label} เป็นของธนาคารไหน", "Which bank is ${a.label}?")) }, text = { Column(Modifier.heightIn(max = 380.dp).verticalScrollCompat()) { Bank.entries.forEach { b -> TextButton(onClick = { bankFor = null; vm.setPrefs { it.copy(bankApps = it.bankApps + (a.packageName to b)) } }) { Text(bankLabel(b)) } } } }, confirmButton = {}, dismissButton = { TextButton(onClick = { bankFor = null }) { Text(t("ยกเลิก", "Cancel")) } }) }
}
