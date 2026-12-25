package com.mewwallet.app

import android.app.Application
import android.content.Context
import com.mewwallet.app.backup.BackupManager
import com.mewwallet.app.data.database.MewDatabase
import com.mewwallet.app.data.repository.PrefsStore
import com.mewwallet.app.data.repository.WalletRepository
import com.mewwallet.app.security.CryptoBox
import com.mewwallet.app.security.DatabaseKey
import com.mewwallet.app.security.ImageVault
import com.mewwallet.app.service.ocr.SlipReader
import com.mewwallet.app.service.update.Updater
import com.mewwallet.app.service.work.Notifier
import com.mewwallet.app.service.work.ReminderWorker
import com.mewwallet.app.service.work.SavingWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Hand-written dependency graph: small enough that a DI framework would only add build risk. */
class AppGraph(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs = PrefsStore(context)
    private val box = CryptoBox()
    val database: MewDatabase = MewDatabase.open(context, DatabaseKey(context, box).passphrase(MewDatabase.NAME))
    val repository = WalletRepository(database, scope)
    val vault = ImageVault(context, box)
    val backup = BackupManager(database)
    val slipReader = SlipReader(context)
    val updater = Updater(context)
    val notifier = Notifier(context, repository, prefs)
}

class MewApp : Application() {
    /** Null when the encrypted database cannot be opened; the UI then explains instead of wiping anything. */
    val graph: AppGraph? by lazy { runCatching { AppGraph(this) }.getOrNull() }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        CoroutineScope(Dispatchers.IO).launch {
            val g = graph ?: return@launch
            runCatching { g.repository.prepare(); g.repository.pruneEvents(); g.vault.keepOnly(g.repository.usedImages()) }
        }
        ReminderWorker.schedule(this)
        SavingWorker.schedule(this)
    }
}

val Context.graph: AppGraph? get() = (applicationContext as MewApp).graph
