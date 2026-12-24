package com.mewwallet.app.ui.settings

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
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.Image
import androidx.fragment.app.FragmentActivity
import com.mewwallet.app.backup.BackupCodec
import com.mewwallet.app.security.AppLock
import com.mewwallet.app.ui.ExportKind
import com.mewwallet.app.ui.transactions.VaultImage

fun themeLabel(x: ThemeChoice) = when (x) { ThemeChoice.SYSTEM -> t("ตามระบบ", "System"); ThemeChoice.PINK -> "Pink Pastel"; ThemeChoice.MINT -> "Mint Green"; ThemeChoice.LAVENDER -> "Lavender"; ThemeChoice.CREAM -> "Cream Minimal"; ThemeChoice.DARK -> "Dark Mode" }

@Composable
fun SettingsScreen(vm: MainViewModel, activity: FragmentActivity, go: (String) -> Unit) {
    val w by vm.wallet.collectAsState(); val p by vm.prefs.collectAsState(); var name by remember { mutableStateOf<String?>(null) }; var wipe by remember { mutableIntStateOf(0) }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) vm.act { val old = vm.repo.setting(Wallet.PROFILE); vm.repo.putSetting(Wallet.PROFILE, vm.storeImage(u)); if (!old.isNullOrEmpty()) vm.g.vault.delete(old) } }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (!ok) vm.say(t("ยังไม่ได้อนุญาตการแจ้งเตือน เปิดได้ในตั้งค่าของมือถือ", "Notifications are not allowed. You can change this in the phone's settings.")) }
    fun needPermission() { if (Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS) }
    Page(t("ตั้งค่า", "Settings"), null) {
        MewCard { Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp).clip(CircleShape).clickable(onClickLabel = t("เปลี่ยนรูปโปรไฟล์", "Change picture")) { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { val img = w.settings[Wallet.PROFILE]?.takeIf { it.isNotEmpty() }; if (img != null) VaultImage(vm.g.vault, img, Modifier.fillMaxSize(), crop = true) else MewCat(Mood.HAPPY, 72.dp) }
            Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(w.nickname, style = MaterialTheme.typography.titleLarge); TextButton(onClick = { name = w.nickname }) { Text(t("แก้ชื่อเล่น", "Edit nickname")) } }
        } }
        MewCard {
            LinkRow("👛", t("บัญชี", "Accounts"), "${w.accounts.count { !it.archived }}") { go("accounts") }; LinkRow("🏷️", t("หมวดหมู่", "Categories")) { go("categories") }; LinkRow("🎯", t("งบประมาณ", "Budgets")) { go("budgets") }
            LinkRow("🐷", "Mew's Dream") { go("goals") }; LinkRow("🧾", t("รายจ่ายประจำ", "Recurring bills")) { go("recurring") }; LinkRow("✨", t("ระบบอัตโนมัติ", "Automation")) { go("automation") }
        }
        MewCard {
            Text(t("หน้าตา", "Look"), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(6.dp)); Chips(ThemeChoice.entries, p.theme, { themeLabel(it) }) { x -> vm.setPrefs { it.copy(theme = x) } }
            Chips(listOf(false, true), p.english, { if (it) "English" else "ไทย" }) { x -> vm.setPrefs { it.copy(english = x) } }
            SwitchRow(t("ภาพเคลื่อนไหว", "Animations"), checked = p.animations) { v -> vm.setPrefs { it.copy(animations = v) } }; SwitchRow(t("ข้อความพิเศษและกำลังใจ", "Sweet messages"), checked = p.sweetMessages) { v -> vm.setPrefs { it.copy(sweetMessages = v) } }
            Text(t("สกุลเงิน: บาทไทย (THB)", "Currency: Thai baht (THB)"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MewCard {
            Text(t("ความเป็นส่วนตัว", "Privacy"), style = MaterialTheme.typography.titleMedium)
            SwitchRow(t("ล็อกแอปด้วยลายนิ้วมือ", "Lock with fingerprint"), t("ใช้ใบหน้าหรือรหัสหน้าจอของมือถือแทนได้", "Face or the phone's screen lock also work"), p.lock) { v ->
                if (v && !AppLock.available(activity)) vm.say(t("ตั้งลายนิ้วมือหรือรหัสหน้าจอในมือถือก่อนนะ", "Set up a fingerprint or screen lock on the phone first")) else AppLock.ask(activity, t("ยืนยันว่าเป็น${w.nickname}", "Confirm it's you")) { ok -> if (ok) vm.setPrefs { it.copy(lock = v) } } }
            if (p.lock) Chips(listOf(0, 30, 60, 300), p.lockAfterSeconds, { when (it) { 0 -> t("ล็อกทันที", "At once"); 30 -> t("30 วินาที", "30 s"); 60 -> t("1 นาที", "1 min"); else -> t("5 นาที", "5 min") } }) { x -> vm.setPrefs { it.copy(lockAfterSeconds = x) } }
            SwitchRow(t("ซ่อนยอดเงิน", "Hide amounts"), checked = p.hideBalance) { v -> vm.setPrefs { it.copy(hideBalance = v) } }; SwitchRow(t("กันการจับภาพหน้าจอ", "Block screenshots"), checked = p.blockScreenshots) { v -> vm.setPrefs { it.copy(blockScreenshots = v) } }
            SwitchRow(t("ไม่แสดงจำนวนเงินในการแจ้งเตือน", "No amounts in notifications"), checked = p.privateNotifications) { v -> vm.setPrefs { it.copy(privateNotifications = v) } }
        }
        MewCard {
            Text(t("การแจ้งเตือน", "Notifications"), style = MaterialTheme.typography.titleMedium)
            SwitchRow(t("เตือนบิลใกล้ครบกำหนด", "Bill reminders"), checked = p.reminders) { v -> if (v) needPermission(); vm.setPrefs { it.copy(reminders = v) } }; SwitchRow(t("เตือนเมื่อใกล้เต็มงบ", "Budget alerts"), checked = p.budgetAlerts) { v -> if (v) needPermission(); vm.setPrefs { it.copy(budgetAlerts = v) } }
            if (Build.VERSION.SDK_INT >= 33) SecondaryButton(t("อนุญาตให้แอปแจ้งเตือน", "Allow notifications")) { needPermission() }
        }
        MewCard { LinkRow("🔐", t("สำรองและกู้คืน", "Backup and restore")) { go("backup") }; LinkRow("📤", t("ส่งออกรายงาน", "Export")) { go("export") }; LinkRow("📥", t("นำเข้ารายการเดินบัญชี", "Import statement")) { go("import") }; LinkRow("🚀", t("อัปเดตแอป", "Update")) { go("update") }; LinkRow("💌", t("เกี่ยวกับ MewWallet", "About MewWallet")) { go("about") } }
        MewCard { LinkRow("🗑️", t("ลบข้อมูลทั้งหมด", "Delete all data"), danger = true) { wipe = 1 } }
    }
    name?.let { n -> AlertDialog(onDismissRequest = { name = null }, title = { Text(t("ชื่อเล่น", "Nickname")) }, text = { Field(n, t("อยากให้เรียกว่าอะไร", "What should I call you?")) { name = it.take(20) } }, confirmButton = { TextButton(onClick = { name = null; vm.act { vm.repo.putSetting(Wallet.NICKNAME, n.trim()) } }) { Text(t("บันทึก", "Save")) } }, dismissButton = { TextButton(onClick = { name = null }) { Text(t("ยกเลิก", "Cancel")) } }) }
    if (wipe == 1) Confirm(t("ลบข้อมูลทั้งหมดไหม", "Delete everything?"), t("รายการ บัญชี เป้าหมาย รูป และการตั้งค่าจะหายทั้งหมด แนะนำให้สำรองข้อมูลก่อนนะ", "All items, accounts, goals, pictures and settings will be gone. Make a backup first."), t("ไปต่อ", "Continue"), true, onDismiss = { wipe = 0 }) { wipe = 2 }
    if (wipe == 2) { var typed by remember { mutableStateOf("") }; val word = t("ลบ", "DELETE"); AlertDialog(onDismissRequest = { wipe = 0 }, title = { Text(t("พิมพ์คำว่า “$word” เพื่อยืนยัน", "Type “$word” to confirm")) }, text = { Field(typed, word) { typed = it } }, confirmButton = { TextButton(enabled = typed.trim() == word, onClick = { wipe = 0; vm.wipe {} }) { Text(t("ลบถาวร", "Delete for good"), color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onClick = { wipe = 0 }) { Text(t("ยกเลิก", "Cancel")) } }) }
}

@Composable
private fun PasswordField(value: String, label: String, onChange: (String) -> Unit) = OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = RoundedCornerShape(16.dp))

@Composable
fun BackupScreen(vm: MainViewModel, back: () -> Unit) {
    val busy by vm.busy.collectAsState(); var pw by remember { mutableStateOf("") }; var again by remember { mutableStateOf("") }; var old by remember { mutableStateOf("") }; var ask by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { u -> if (u != null) { vm.backup(pw.toCharArray(), u); pw = ""; again = "" } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) { vm.restore(old.toCharArray(), u); old = "" } }
    Page(t("สำรองและกู้คืน", "Backup and restore"), back) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        MewCard { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("สำรองข้อมูล", "Back up"), style = MaterialTheme.typography.titleLarge); Text(t("ไฟล์เข้ารหัสด้วยรหัสผ่านที่ตั้งเอง ใช้กู้คืนบนมือถือเครื่องใหม่ได้ ถ้าลืมรหัสผ่านจะเปิดไฟล์ไม่ได้เลย ไม่รวมรูปภาพและการตั้งค่าของเครื่อง", "Encrypted with your own password, so it works on a new phone. A forgotten password cannot be recovered. Pictures and phone settings are not included."), style = MaterialTheme.typography.bodySmall)
            PasswordField(pw, t("ตั้งรหัสผ่านสำรอง (อย่างน้อย ${BackupCodec.MIN_PASSWORD} ตัว)", "Backup password (${BackupCodec.MIN_PASSWORD}+ characters)")) { pw = it }; PasswordField(again, t("พิมพ์อีกครั้ง", "Again")) { again = it }
            if (again.isNotEmpty() && pw != again) Text(t("รหัสผ่านไม่ตรงกัน", "Passwords do not match"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            PrimaryButton(t("สร้างไฟล์สำรอง", "Create backup"), enabled = !busy && pw.length >= BackupCodec.MIN_PASSWORD && pw == again) { save.launch("MewWallet-${LocalDate.now(BANGKOK)}.mewbackup") }
        } }
        MewCard { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("กู้คืนข้อมูล", "Restore"), style = MaterialTheme.typography.titleLarge); Text(t("ข้อมูลในเครื่องนี้จะถูกแทนที่ ถ้าไฟล์เสียหรือรหัสผิด ข้อมูลเดิมจะไม่เปลี่ยน", "This replaces the data on this phone. With a damaged file or wrong password nothing changes."), style = MaterialTheme.typography.bodySmall)
            PasswordField(old, t("รหัสผ่านของไฟล์สำรอง", "Password of the backup")) { old = it }; SecondaryButton(t("เลือกไฟล์สำรอง", "Choose backup file"), enabled = !busy && old.isNotEmpty()) { ask = true }
        } }
    }
    if (ask) Confirm(t("แทนที่ข้อมูลปัจจุบันไหม", "Replace current data?"), t("ถ้ายังไม่แน่ใจ สำรองข้อมูลปัจจุบันไว้ก่อนนะ", "If unsure, back up the current data first"), t("กู้คืน", "Restore"), true, onDismiss = { ask = false }) { ask = false; open.launch(arrayOf("*/*")) }
}

@Composable
fun ExportScreen(vm: MainViewModel, back: () -> Unit) {
    val busy by vm.busy.collectAsState(); val today = LocalDate.now(BANGKOK); var from by rememberSaveable { mutableLongStateOf(today.withDayOfMonth(1).toEpochDay()) }; var to by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }; var pick by remember { mutableIntStateOf(0) }
    val a = LocalDate.ofEpochDay(minOf(from, to)); val b = LocalDate.ofEpochDay(maxOf(from, to)).plusDays(1)
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportKind.CSV.mime)) { u -> if (u != null) vm.export(ExportKind.CSV, a, b, u) }
    val xlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportKind.XLSX.mime)) { u -> if (u != null) vm.export(ExportKind.XLSX, a, b, u) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportKind.PDF.mime)) { u -> if (u != null) vm.export(ExportKind.PDF, a, b, u) }
    Page(t("ส่งออกรายงาน", "Export"), back) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Notice(t("ไฟล์ CSV, Excel และ PDF ไม่ได้เข้ารหัส ใครเปิดได้ก็เห็นข้อมูลการเงิน เก็บและส่งต่ออย่างระวังนะ", "CSV, Excel and PDF files are not encrypted. Anyone who opens them can see your finances."), "⚠️")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SecondaryButton(ThaiDates.format(a, !Lang.english), Modifier.weight(1f)) { pick = 1 }; SecondaryButton(ThaiDates.format(b.minusDays(1), !Lang.english), Modifier.weight(1f)) { pick = 2 } }
        val file = "MewWallet_${a}_${b.minusDays(1)}"
        PrimaryButton(t("รายงาน PDF พร้อมกราฟ", "PDF report with charts"), enabled = !busy) { pdf.launch("$file.pdf") }; SecondaryButton("Excel (.xlsx)", enabled = !busy) { xlsx.launch("$file.xlsx") }; SecondaryButton("CSV", enabled = !busy) { csv.launch("$file.csv") }
    }
    if (pick > 0) PickDate(if (pick == 1) a else b.minusDays(1), { pick = 0 }) { if (pick == 1) from = it.toEpochDay() else to = it.toEpochDay() }
}

@Composable
fun CategoriesScreen(vm: MainViewModel, back: () -> Unit) {
    val w by vm.wallet.collectAsState(); var type by rememberSaveable { mutableStateOf(TxType.EXPENSE) }; var edit by remember { mutableStateOf<CategoryEntity?>(null) }
    Page(t("หมวดหมู่", "Categories"), back) {
        Chips(listOf(TxType.EXPENSE, TxType.INCOME), type, { typeLabel(it) }) { type = it }
        MewCard { w.categories.filter { it.type == type }.forEach { c -> Row(Modifier.fillMaxWidth().clickable { edit = c }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Badge(Emoji.of(c.icon), c.color, 40.dp); Text(c.label, Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.titleMedium); if (c.hidden) Text(t("ซ่อนอยู่", "Hidden"), style = MaterialTheme.typography.bodySmall) } } }
        PrimaryButton(t("สร้างหมวดหมู่", "New category")) { edit = CategoryEntity(name = "", nameEn = "", type = type, icon = "heart", color = Palette[0], sortOrder = 500) }
    }
    edit?.let { c ->
        var n by remember(c) { mutableStateOf(c.label) }; var icon by remember(c) { mutableStateOf(c.icon) }; var color by remember(c) { mutableIntStateOf(c.color) }
        AlertDialog(onDismissRequest = { edit = null }, title = { Text(if (c.id == 0L) t("หมวดหมู่ใหม่", "New category") else c.label) }, text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Field(n, t("ชื่อ", "Name")) { n = it.take(30) }; EmojiRow(Emoji.category.keys.toList(), icon) { icon = it }; ColorRow(color) { color = it } } },
            confirmButton = { TextButton(enabled = n.isNotBlank(), onClick = { edit = null; val v = n.trim(); vm.act(t("บันทึกแล้ว", "Saved")) { vm.repo.saveCategory(if (Lang.english && c.id != 0L) c.copy(nameEn = v, icon = icon, color = color, hidden = false) else c.copy(name = v, nameEn = if (c.code == null) v else c.nameEn, icon = icon, color = color, hidden = false)) } }) { Text(t("บันทึก", "Save")) } },
            dismissButton = { Row { if (c.id != 0L && c.code?.startsWith("uncat") != true) TextButton(onClick = { edit = null; vm.act { vm.repo.removeCategory(c) } }) { Text(if (c.code == null) t("ลบ", "Delete") else t("ซ่อน", "Hide"), color = MaterialTheme.colorScheme.error) }; TextButton(onClick = { edit = null }) { Text(t("ยกเลิก", "Cancel")) } } })
    }
}

@Composable
fun AboutScreen(vm: MainViewModel, back: () -> Unit) {
    val p by vm.prefs.collectAsState(); val c = LocalContext.current; var taps by remember { mutableIntStateOf(0) }; val version = remember { runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull().orEmpty() }
    Page(t("เกี่ยวกับ", "About"), back) {
        Box {
            if (p.sweetMessages) FloatingHearts(Modifier.matchParentSize(), 9)
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Image(painterResource(R.drawable.logo_mewwallet), t("โลโก้ MewWallet", "MewWallet logo"), Modifier.size(132.dp).clip(RoundedCornerShape(36.dp)).clickable { taps++ })
                Text("MewWallet", style = MaterialTheme.typography.headlineMedium)
                if (p.sweetMessages) {
                    // This letter stays in Thai in both languages: it is a personal note, not interface text.
                    MewCard { Text("ถึงมิว ♡", style = MaterialTheme.typography.titleLarge); Spacer(Modifier.height(10.dp))
                        listOf("แอปนี้ตั้งใจสร้างให้มิวโดยเฉพาะ", "อยากให้เรื่องเงิน\u200Bของ\u200Bมิวเป็นเรื่องง่ายขึ้น อยากให้มิวเก็บเงินได้ตามความฝัน ซื้อของที่อยากได้ และมีความสุขในทุก ๆ วัน", "ไม่ว่าจะเป็นเงินจำนวนมากหรือน้อย ทุกความตั้งใจ\u200Bของ\u200Bมิวมีความหมายเสมอ", "Made with love, just for Mew.").forEach { Text(it, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyLarge) } }
                    MewCat(Mood.ENCOURAGING, 140.dp, breathe = true)
                }
                Text(t("เวอร์ชัน ", "Version ") + version, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(t("ข้อมูลการเงินอยู่ในมือถือเครื่องนี้เท่านั้น อินเทอร์เน็ตใช้แค่อัปเดตแอป", "Financial data stays on this phone. The internet is only used for app updates."), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (taps >= 5 && p.sweetMessages) AlertDialog(onDismissRequest = { taps = 0 }, confirmButton = { TextButton(onClick = { taps = 0 }) { Text("♡") } }, text = { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { PopCat(Mood.CELEBRATION, 160.dp); Spacer(Modifier.height(12.dp)); Text("มีคนตั้งใจทำแอปนี้ให้มิวนะ ♡", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) } })
}
