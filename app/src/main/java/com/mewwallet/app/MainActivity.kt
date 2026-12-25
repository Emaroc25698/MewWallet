package com.mewwallet.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mewwallet.app.domain.usecase.Mood
import com.mewwallet.app.navigation.MewNav
import com.mewwallet.app.navigation.openTab
import com.mewwallet.app.security.AppLock
import com.mewwallet.app.ui.MainViewModel
import com.mewwallet.app.service.update.UpdateState
import com.mewwallet.app.ui.components.Confirm
import com.mewwallet.app.ui.components.EmptyState
import com.mewwallet.app.ui.onboarding.OnboardingScreen
import com.mewwallet.app.ui.scanner.ScannerViewModel
import com.mewwallet.app.ui.splash.SplashScreen
import com.mewwallet.app.ui.theme.Lang
import com.mewwallet.app.ui.theme.LocalExtra
import com.mewwallet.app.ui.theme.MewTheme
import com.mewwallet.app.ui.theme.t
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val vm: MainViewModel by viewModels()
    private var unlocked by mutableStateOf(false)
    private var leftAt = 0L
    private var asking = false
    private var pendingRoute by mutableStateOf<String?>(null)
    private var pendingPictures by mutableStateOf<List<Uri>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { !vm.prefs.value.loaded }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receive(intent)
        // A rotation keeps the session open; a killed process does not.
        unlocked = lastNonConfigUnlocked && savedInstanceState != null
        lifecycleScope.launch { vm.prefs.collect { p -> if (p.loaded) { Lang.english = p.english; if (p.blockScreenshots) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) } } }
        setContent { Root() }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); receive(intent) }

    private fun receive(i: Intent?) {
        when (i?.action) {
            Intent.ACTION_SEND -> if (i.type?.startsWith("image/") == true) pendingPictures = listOfNotNull(stream(i))
            Intent.ACTION_SEND_MULTIPLE -> if (i.type?.startsWith("image/") == true) pendingPictures = streams(i).take(30)
            else -> i?.getStringExtra(EXTRA_ROUTE)?.takeIf { it in ROUTES }?.let { pendingRoute = it }
        }
    }

    @Suppress("DEPRECATION")
    private fun stream(i: Intent): Uri? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableExtra(Intent.EXTRA_STREAM)
    @Suppress("DEPRECATION")
    private fun streams(i: Intent): List<Uri> = (if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch {
            val p = vm.prefs.first { it.loaded }
            if (!p.lock) { changeLock(true); return@launch }
            if (leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > p.lockAfterSeconds * 1000L) changeLock(false)
            if (!unlocked) askUnlock()
        }
    }

    override fun onStop() { leftAt = SystemClock.elapsedRealtime(); super.onStop() }

    private fun changeLock(v: Boolean) { unlocked = v; lastNonConfigUnlocked = v }

    private fun askUnlock() {
        if (asking) return
        if (!AppLock.available(this)) {
            // The phone's own lock was removed, so there is nothing left to check against.
            changeLock(true); vm.say(t("มือถือไม่มีล็อกหน้าจอแล้ว แอปจึงล็อกไม่ได้", "The phone has no screen lock any more, so the app cannot lock")); return
        }
        asking = true; AppLock.ask(this, t("ปลดล็อก MewWallet", "Unlock MewWallet")) { ok -> asking = false; if (ok) changeLock(true) }
    }

    @Composable
    private fun Root() {
        val p by vm.prefs.collectAsState()
        if (!p.loaded) return
        MewTheme(p.theme, p.animations, p.sweetMessages) {
            val dark = LocalExtra.current.dark
            // The app theme can differ from the phone's, so the status bar icons follow the app.
            SideEffect { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
            if (vm.graph == null) { Full { EmptyState(Mood.ERROR, t("เปิดฐานข้อมูลไม่ได้", "The database cannot be opened"), t("แอปยังไม่ได้ลบอะไร ลองรีสตาร์ตมือถือ ถ้ายังไม่ได้ ให้ติดตั้งแอปใหม่แล้วกู้คืนจากไฟล์สำรอง", "Nothing was deleted. Restart the phone. If that fails, reinstall and restore your backup.")) }; return@MewTheme }
            var splash by rememberSaveable { mutableStateOf(true) }
            if (splash) { SplashScreen { splash = false }; return@MewTheme }
            if (p.lock && !unlocked) { Full { EmptyState(Mood.SLEEPY, t("MewWallet ล็อกอยู่", "MewWallet is locked"), action = t("ปลดล็อก", "Unlock")) { askUnlock() } }; return@MewTheme }
            val snack = remember { SnackbarHostState() }
            LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }
            Box(Modifier.fillMaxSize()) {
                var start by rememberSaveable { mutableStateOf("home") }
                if (!p.onboarded) OnboardingScreen(vm) { auto -> start = if (auto) "automation" else "home" }
                else {
                    val nav = rememberNavController(); val scanner: ScannerViewModel by viewModels()
                    MewNav(vm, scanner, nav, this@MainActivity, start)
                    LaunchedEffect(start) { start = "home" }
                    val update by vm.g.updater.state.collectAsState(); var later by rememberSaveable { mutableStateOf(false) }
                    LaunchedEffect(Unit) { if (p.checkUpdates) vm.g.updater.check(quiet = true) }
                    val here by nav.currentBackStackEntryAsState()
                    (update as? UpdateState.Available)?.let { u ->
                        if (!later && here?.destination?.route == "home") Confirm(t("มีเวอร์ชันใหม่ ${u.v.name} ♡", "Version ${u.v.name} is ready ♡"), u.v.notes.ifBlank { t("ข้อมูลเดิมอยู่ครบ ใช้เวลาไม่นาน", "Your data stays. It only takes a moment.") }, t("ดูอัปเดต", "See update"), no = t("ไว้ก่อน", "Later"), onDismiss = { later = true }) { later = true; nav.navigate("update") { launchSingleTop = true } }
                    }
                    LaunchedEffect(pendingPictures) { if (pendingPictures.isNotEmpty()) { val u = pendingPictures; pendingPictures = emptyList(); scanner.addPictures(u); nav.openTab("scan") } }
                    LaunchedEffect(pendingRoute) { pendingRoute?.let { pendingRoute = null; nav.navigate(it) { launchSingleTop = true } } }
                }
                SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp))
            }
        }
    }

    @Composable
    private fun Full(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp), contentAlignment = Alignment.Center) { content() }

    companion object {
        const val EXTRA_ROUTE = "route"
        private val ROUTES = setOf("budgets", "recurring", "review", "goals")
        private var lastNonConfigUnlocked = false
    }
}
