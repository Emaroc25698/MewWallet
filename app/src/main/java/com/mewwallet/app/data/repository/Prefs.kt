package com.mewwallet.app.data.repository

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mewwallet.app.domain.model.Bank
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("mew_settings")

enum class ThemeChoice { SYSTEM, PINK, MINT, LAVENDER, CREAM, DARK }

/** Settings that belong to this phone. */
data class DevicePrefs(
    val loaded: Boolean = false,
    val onboarded: Boolean = false,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val english: Boolean = false,
    val hideBalance: Boolean = false,
    val lock: Boolean = false,
    val lockAfterSeconds: Int = 30,
    val blockScreenshots: Boolean = false,
    val privateNotifications: Boolean = true,
    val reminders: Boolean = true,
    val budgetAlerts: Boolean = true,
    val sweetMessages: Boolean = true,
    val checkUpdates: Boolean = true,
    val animations: Boolean = true,
    val readNotifications: Boolean = false,
    val autoSave: Boolean = false,
    val ocr: Boolean = true,
    val keepSamples: Boolean = false,
    /** package name -> bank, chosen by Mew from the apps really installed on this phone. */
    val bankApps: Map<String, Bank> = emptyMap(),
)

class PrefsStore(private val context: Context) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded"); val theme = stringPreferencesKey("theme"); val english = booleanPreferencesKey("english")
        val hide = booleanPreferencesKey("hide"); val lock = booleanPreferencesKey("lock"); val lockAfter = intPreferencesKey("lockAfter")
        val shots = booleanPreferencesKey("shots"); val private = booleanPreferencesKey("private"); val reminders = booleanPreferencesKey("reminders")
        val budget = booleanPreferencesKey("budgetAlerts"); val sweet = booleanPreferencesKey("sweet"); val anim = booleanPreferencesKey("anim"); val updates = booleanPreferencesKey("updates")
        val read = booleanPreferencesKey("read"); val auto = booleanPreferencesKey("auto"); val ocr = booleanPreferencesKey("ocr")
        val samples = booleanPreferencesKey("samples"); val banks = stringSetPreferencesKey("banks")
    }

    val flow: Flow<DevicePrefs> = context.store.data.map(::read)

    private fun read(p: Preferences): DevicePrefs {
        val d = DevicePrefs()
        return DevicePrefs(
            loaded = true, onboarded = p[K.onboarded] ?: false, theme = ThemeChoice.entries.firstOrNull { it.name == p[K.theme] } ?: d.theme,
            english = p[K.english] ?: d.english, hideBalance = p[K.hide] ?: d.hideBalance, lock = p[K.lock] ?: d.lock, lockAfterSeconds = p[K.lockAfter] ?: d.lockAfterSeconds,
            blockScreenshots = p[K.shots] ?: d.blockScreenshots, privateNotifications = p[K.private] ?: d.privateNotifications, reminders = p[K.reminders] ?: d.reminders,
            budgetAlerts = p[K.budget] ?: d.budgetAlerts, sweetMessages = p[K.sweet] ?: d.sweetMessages, animations = p[K.anim] ?: d.animations, checkUpdates = p[K.updates] ?: d.checkUpdates,
            readNotifications = p[K.read] ?: d.readNotifications, autoSave = p[K.auto] ?: d.autoSave, ocr = p[K.ocr] ?: d.ocr, keepSamples = p[K.samples] ?: d.keepSamples,
            bankApps = p[K.banks].orEmpty().mapNotNull { s -> Bank.entries.firstOrNull { it.name == s.substringAfter('|') }?.let { s.substringBefore('|') to it } }.toMap(),
        )
    }

    suspend fun update(change: (DevicePrefs) -> DevicePrefs) {
        context.store.edit { p ->
            val n = change(read(p))
            p[K.onboarded] = n.onboarded; p[K.theme] = n.theme.name; p[K.english] = n.english; p[K.hide] = n.hideBalance; p[K.lock] = n.lock; p[K.lockAfter] = n.lockAfterSeconds
            p[K.shots] = n.blockScreenshots; p[K.private] = n.privateNotifications; p[K.reminders] = n.reminders; p[K.budget] = n.budgetAlerts; p[K.sweet] = n.sweetMessages
            p[K.anim] = n.animations; p[K.updates] = n.checkUpdates; p[K.read] = n.readNotifications; p[K.auto] = n.autoSave; p[K.ocr] = n.ocr; p[K.samples] = n.keepSamples
            p[K.banks] = n.bankApps.map { "${it.key}|${it.value.name}" }.toSet()
        }
    }

    suspend fun clear() { context.store.edit { it.clear() } }
}
