package com.mewwallet.app.service.notification

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.mewwallet.app.data.repository.DevicePrefs
import com.mewwallet.app.domain.model.Bank
import com.mewwallet.app.graph
import com.mewwallet.app.service.parser.ParserRegistry
import com.mewwallet.app.service.parser.RawNotification
import com.mewwallet.app.service.parser.SensitiveFilter
import com.mewwallet.app.utils.sha256
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Reads notifications only from the apps Mew picked. The allowlist is checked before any text is touched,
 * nothing leaves the phone, and nothing is logged.
 */
class BankNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val oneAtATime = Mutex()

    override fun onListenerConnected() {
        // Catch up on bank alerts still in the shade; ones already handled are recognised by their hash.
        val shown = runCatching { activeNotifications?.toList() }.getOrNull().orEmpty()
        shown.forEach(::handle)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) { if (sbn != null) handle(sbn) }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        scope.launch {
            val g = graph ?: return@launch
            val prefs = g.prefs.flow.first()
            val bank = allowedBank(prefs, sbn.packageName) ?: return@launch
            val n = sbn.notification ?: return@launch
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return@launch
            val x = n.extras ?: return@launch
            fun text(key: String) = x.getCharSequence(key)?.toString().orEmpty().take(2_000)
            val raw = RawNotification(sbn.packageName, text(Notification.EXTRA_TITLE), text(Notification.EXTRA_TEXT), text(Notification.EXTRA_BIG_TEXT), sbn.postTime, sbn.key.orEmpty())
            if (raw.body.isBlank() || SensitiveFilter.isSensitive(raw.body)) return@launch
            oneAtATime.withLock {
                runCatching {
                    val parsed = ParserRegistry.forBank(bank).parse(raw)
                    val sample = if (prefs.keepSamples) SensitiveFilter.mask(raw.body) else null
                    // Messages without a readable amount are noted only when sample mode is on.
                    if (parsed == null && sample == null) return@withLock
                    val hash = sha256("${raw.packageName}|${raw.key}|${raw.postedAt}|${raw.body}")
                    val result = g.repository.ingestNotification(parsed, raw.packageName, bank, hash, raw.postedAt, prefs.autoSave, sample)
                    if (result != null) g.notifier.afterChange()
                }
            }
        }
    }

    private fun allowedBank(p: DevicePrefs, pkg: String): Bank? = if (p.readNotifications) p.bankApps[pkg] else null

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}

data class InstalledApp(val packageName: String, val label: String, val suggested: Bank?)

object NotificationAccess {
    fun granted(c: Context): Boolean {
        val list = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty()
        return list.split(':').any { ComponentName.unflattenFromString(it)?.packageName == c.packageName }
    }
    fun settingsIntent() = Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")

    /** Package names come from this phone, never from a hard-coded guess. The name match is only a suggestion. */
    fun installedApps(c: Context): List<InstalledApp> {
        val pm: PackageManager = c.packageManager
        @Suppress("DEPRECATION")
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.distinctBy { it.first }.filter { it.first != c.packageName }
            .map { (p, l) -> InstalledApp(p, l, Bank.fromAppName(l)) }
            .sortedWith(compareBy({ it.suggested == null }, { it.label.lowercase() }))
    }
}
