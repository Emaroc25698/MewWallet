package com.mewwallet.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mewwallet.app.AppGraph
import com.mewwallet.app.backup.Exporter
import com.mewwallet.app.backup.FileProblem
import com.mewwallet.app.backup.readLimited
import com.mewwallet.app.data.repository.DevicePrefs
import com.mewwallet.app.data.repository.Wallet
import com.mewwallet.app.data.repository.WalletRepository
import com.mewwallet.app.graph
import com.mewwallet.app.service.ocr.ImageLoader
import com.mewwallet.app.service.update.NewVersion
import com.mewwallet.app.ui.theme.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

enum class ExportKind(val mime: String, val ext: String) { CSV("text/csv", "csv"), XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"), PDF("application/pdf", "pdf") }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val graph: AppGraph? = app.graph
    val g: AppGraph get() = requireNotNull(graph)
    val repo: WalletRepository get() = g.repository

    val wallet: StateFlow<Wallet> = graph?.repository?.wallet ?: MutableStateFlow(Wallet())
    val prefs: StateFlow<DevicePrefs> = (graph?.prefs?.flow ?: flowOf(DevicePrefs(loaded = true))).stateIn(viewModelScope, SharingStarted.Eagerly, DevicePrefs())
    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()
    val busy = MutableStateFlow(false)

    fun say(text: String) { messageChannel.trySend(text) }

    /** Every action goes through here, so a failure is always told to Mew and never swallowed. */
    fun act(done: String? = null, moneyChanged: Boolean = false, block: suspend () -> Unit) = viewModelScope.launch {
        try { block(); if (done != null) say(done); if (moneyChanged) g.notifier.afterChange() }
        catch (e: CancellationException) { throw e }
        catch (e: FileProblem) { say(t(e.thai, e.english)) }
        catch (_: Exception) { say(t("ทำรายการไม่สำเร็จ ข้อมูลเดิมยังอยู่ครบนะ", "That didn't work. Your data is unchanged.")) }
    }

    private fun work(done: String, block: suspend () -> Unit) = act { busy.value = true; try { block() } finally { busy.value = false }; say(done) }

    fun setPrefs(change: (DevicePrefs) -> DevicePrefs) = act { g.prefs.update(change) }

    suspend fun storeImage(uri: Uri): String = withContext(Dispatchers.IO) {
        val b = ImageLoader.decode(ImageLoader.read(getApplication(), uri), 1600)
        g.vault.save(java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray())
    }

    fun export(kind: ExportKind, from: LocalDate, toExclusive: LocalDate, target: Uri) = work(t("บันทึกไฟล์แล้ว", "File saved")) {
        withContext(Dispatchers.IO) { val e = Exporter(getApplication(), repo.fresh.first(), from, toExclusive); write(target, when (kind) { ExportKind.CSV -> e.csv(); ExportKind.XLSX -> e.xlsx(); ExportKind.PDF -> e.pdf() }) }
    }

    fun backup(password: CharArray, target: Uri) = work(t("สำรองข้อมูลเรียบร้อย เก็บรหัสผ่านไว้ดี ๆ นะ ♡", "Backup saved. Keep the password safe ♡")) {
        try { val b = g.backup.create(password); withContext(Dispatchers.IO) { write(target, b) } } finally { password.fill(' ') }
    }

    fun restore(password: CharArray, source: Uri) = work(t("กู้คืนข้อมูลเรียบร้อย ♡", "Data restored ♡")) {
        try {
            val b = withContext(Dispatchers.IO) { getApplication<Application>().contentResolver.openInputStream(source)?.use { it.readLimited(200L * 1024 * 1024) } } ?: throw FileProblem("เปิดไฟล์ไม่ได้", "Cannot open this file.")
            g.backup.restore(b, password); g.vault.keepOnly(repo.usedImages())
        } finally { password.fill(' ') }
    }

    private fun write(target: Uri, bytes: ByteArray) {
        // "wt" truncates, so replacing a longer old file never leaves its tail behind.
        val cr = getApplication<Application>().contentResolver
        (cr.openOutputStream(target, "wt") ?: throw FileProblem("เขียนไฟล์ไม่ได้", "Cannot write the file.")).use { it.write(bytes) }
    }

    fun checkUpdate() = act { g.updater.check(quiet = false) }
    /** Runs in the app's scope so that leaving the page does not cut the download. */
    fun startUpdate(v: NewVersion) { g.scope.launch { g.updater.downloadAndInstall(v) } }

    fun wipe(done: () -> Unit) = act { repo.wipe(); g.vault.keepOnly(emptySet()); g.prefs.clear(); done() }
}
