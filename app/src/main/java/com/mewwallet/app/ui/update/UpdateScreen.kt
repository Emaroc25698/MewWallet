package com.mewwallet.app.ui.update

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mewwallet.app.BuildConfig
import com.mewwallet.app.domain.usecase.Mood
import com.mewwallet.app.service.update.NewVersion
import com.mewwallet.app.service.update.UpdateState
import com.mewwallet.app.ui.MainViewModel
import com.mewwallet.app.ui.components.*
import com.mewwallet.app.ui.theme.t

@Composable
fun UpdateScreen(vm: MainViewModel, back: () -> Unit) {
    val s by vm.g.updater.state.collectAsState(); val p by vm.prefs.collectAsState(); val c = LocalContext.current
    var explain by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (s is UpdateState.Idle || s is UpdateState.UpToDate || s is UpdateState.Failed) vm.g.updater.check(quiet = false) }
    fun update(v: NewVersion) { if (vm.g.updater.mayInstall()) vm.startUpdate(v) else explain = true }
    Page(t("อัปเดตแอป", "Update"), back) {
        when (val x = s) {
            UpdateState.Idle, UpdateState.Checking -> EmptyState(Mood.THINKING, t("กำลังดูว่ามีเวอร์ชันใหม่ไหม…", "Looking for a new version…"))
            UpdateState.UpToDate -> { EmptyState(Mood.HAPPY, t("เป็นเวอร์ชันล่าสุดแล้ว ♡", "You have the latest version ♡")); SecondaryButton(t("เช็กอีกครั้ง", "Check again")) { vm.checkUpdate() } }
            is UpdateState.Available -> {
                EmptyState(Mood.CELEBRATION, t("มีเวอร์ชันใหม่ ${x.v.name} ♡", "Version ${x.v.name} is ready ♡"), t("ขนาดประมาณ ${x.v.size / 1_000_000} MB ข้อมูลเดิมอยู่ครบ", "About ${x.v.size / 1_000_000} MB. Your data stays."))
                if (x.v.notes.isNotBlank()) MewCard { Text(t("มีอะไรใหม่", "What's new"), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(6.dp)); Text(x.v.notes) }
                PrimaryButton(t("อัปเดตเลย", "Update now")) { update(x.v) }
            }
            is UpdateState.Downloading -> { EmptyState(Mood.SAVING, t("กำลังโหลด ${x.percent}%", "Downloading ${x.percent}%"), t("เปิดหน้านี้ไว้ก่อนนะ", "Please keep this page open")); ProgressLine(x.percent / 100f, MaterialTheme.colorScheme.primary) }
            is UpdateState.Installing -> EmptyState(Mood.SAVING, t("กำลังติดตั้ง…", "Installing…"), t("ถ้ามือถือถาม ให้กด “อัปเดต” แอปจะปิดไปเอง แล้วเปิดใหม่ได้เลย", "If the phone asks, press Update. The app closes by itself, then open it again."))
            is UpdateState.Failed -> { EmptyState(Mood.ERROR, t(x.thai, x.english)); PrimaryButton(t("ลองอีกครั้ง", "Try again")) { val v = x.v; if (v != null) update(v) else vm.checkUpdate() } }
        }
        MewCard {
            SwitchRow(t("เช็กเวอร์ชันใหม่ตอนเปิดแอป", "Check when the app opens"), t("ใช้อินเทอร์เน็ตแค่เช็กและโหลดเวอร์ชันใหม่ ไม่ส่งข้อมูลการเงินออกไป", "The internet is used only to check for and download updates. No financial data is sent."), p.checkUpdates) { v -> vm.setPrefs { it.copy(checkUpdates = v) } }
            Text(t("เวอร์ชันในเครื่องนี้ ", "Installed version ") + BuildConfig.VERSION_NAME, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (explain) Confirm(t("อนุญาตให้ MewWallet อัปเดตตัวเอง", "Let MewWallet update itself"), t("ทำครั้งเดียว: หน้าถัดไปให้เปิดสวิตช์ “อนุญาตจากแหล่งที่มานี้” แล้วกดย้อนกลับมากดอัปเดตอีกครั้ง", "Only once: turn on “Allow from this source” on the next page, come back and press update again."), t("ไปเปิดสิทธิ์", "Open settings"), onDismiss = { explain = false }) {
        explain = false; try { c.startActivity(vm.g.updater.permissionIntent()) } catch (_: ActivityNotFoundException) { vm.say(t("เปิดหน้าตั้งค่านี้ไม่ได้ในเครื่องนี้", "This phone cannot open that settings page")) }
    }
}
