package com.mewwallet.app.service.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.mewwallet.app.BuildConfig
import com.mewwallet.app.backup.FileProblem
import com.mewwallet.app.backup.readLimited
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class NewVersion(val code: Int, val name: String, val apk: String, val sha256: String, val size: Long, val notes: String)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val v: NewVersion) : UpdateState
    data class Downloading(val v: NewVersion, val percent: Int) : UpdateState
    data class Installing(val v: NewVersion) : UpdateState
    data class Failed(val thai: String, val english: String, val v: NewVersion?) : UpdateState
}

/**
 * The only code in MewWallet that uses the internet. It downloads two public files and sends nothing about Mew:
 * no account, no identifier, no money data. Android itself refuses an update signed with a different key.
 */
class Updater(private val context: Context) {
    val state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    private val file get() = File(context.cacheDir, "update.apk")

    /** [quiet] is for the check at start: being offline is not worth a message. */
    suspend fun check(quiet: Boolean) {
        if (state.value is UpdateState.Downloading || state.value is UpdateState.Installing) return
        state.value = UpdateState.Checking
        state.value = try {
            val v = withContext(Dispatchers.IO) {
                val c = open(BuildConfig.UPDATE_URL)
                try { parse(c.inputStream.use { String(it.readLimited(64 * 1024), Charsets.UTF_8) }) } finally { c.disconnect() }
            }
            if (v.code > BuildConfig.VERSION_CODE) UpdateState.Available(v) else UpdateState.UpToDate
        } catch (e: CancellationException) { state.value = UpdateState.Idle; throw e }
        catch (_: Exception) { if (quiet) UpdateState.Idle else UpdateState.Failed("เช็กอัปเดตไม่ได้ ลองดูว่าต่ออินเทอร์เน็ตอยู่ไหมนะ", "Could not check. Are you online?", null) }
    }

    fun mayInstall(): Boolean = context.packageManager.canRequestPackageInstalls()
    fun permissionIntent() = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))

    suspend fun downloadAndInstall(v: NewVersion) {
        if (state.value is UpdateState.Downloading || state.value is UpdateState.Installing) return
        state.value = UpdateState.Downloading(v, 0)
        try {
            withContext(Dispatchers.IO) {
                download(v)
                state.value = UpdateState.Installing(v)
                install()
            }
        } catch (e: CancellationException) { state.value = UpdateState.Available(v); throw e }
        catch (e: FileProblem) { file.delete(); state.value = UpdateState.Failed(e.thai, e.english, v) }
        catch (_: Exception) { file.delete(); state.value = UpdateState.Failed("โหลดไม่สำเร็จ แอปเดิมและข้อมูลยังอยู่ครบ ลองอีกครั้งนะ", "The download failed. Your app and data are unchanged.", v) }
    }

    private fun open(url: String): HttpURLConnection {
        val u = URL(url); require(u.protocol == "https")
        val c = u.openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000; c.useCaches = false
        if (c.responseCode != 200) { c.disconnect(); throw IOException("HTTP ${c.responseCode}") }
        return c
    }

    private fun parse(s: String): NewVersion = JSONObject(s).let {
        NewVersion(it.getInt("versionCode"), it.getString("versionName"), URL(URL(BuildConfig.UPDATE_URL), it.getString("apk")).toString(), it.getString("sha256"), it.getLong("size"), it.optString("notes"))
    }

    private fun download(v: NewVersion) {
        if (v.size !in 1..MAX_SIZE) throw IOException("size")
        val md = MessageDigest.getInstance("SHA-256"); val c = open(v.apk); var total = 0L
        try {
            c.inputStream.use { i -> file.outputStream().use { o ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = i.read(buf); if (n < 0) break
                    total += n; if (total > v.size) throw IOException("too long")
                    md.update(buf, 0, n); o.write(buf, 0, n)
                    val pct = (total * 100 / v.size).toInt()
                    if ((state.value as? UpdateState.Downloading)?.percent != pct) state.value = UpdateState.Downloading(v, pct)
                }
            } }
        } finally { c.disconnect() }
        val sha = md.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        val info = context.packageManager.getPackageArchiveInfo(file.path, 0)
        if (total != v.size || !sha.equals(v.sha256, true) || info?.packageName != context.packageName) throw FileProblem("ไฟล์อัปเดตไม่สมบูรณ์ จึงยังไม่ติดตั้ง ลองอีกครั้งนะ", "The update file is incomplete, so it was not installed.")
    }

    private fun install() {
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName); setSize(file.length())
            // From the second in-app update on, Android 12+ may skip its own question. Mew already pressed "update".
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(p)
        installer.openSession(id).use { s ->
            s.openWrite("mew.apk", 0, file.length()).use { o -> file.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(context, id, Intent(context, UpdateReceiver::class.java), flags).intentSender)
        }
        file.delete()
    }

    internal fun onResult(status: Int) {
        val v = (state.value as? UpdateState.Installing)?.v
        state.value = when (status) {
            PackageInstaller.STATUS_SUCCESS -> UpdateState.UpToDate
            PackageInstaller.STATUS_FAILURE_ABORTED -> if (v != null) UpdateState.Available(v) else UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_BLOCKED -> UpdateState.Failed("มือถือบล็อกการติดตั้งนี้ แอปเดิมและข้อมูลยังอยู่ครบ อย่าลบแอปนะ", "The phone blocked this install. Your app and data are safe. Do not uninstall.", v)
            PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateState.Failed("พื้นที่ในมือถือไม่พอ ลบรูปหรือไฟล์ที่ไม่ใช้ก่อนนะ", "Not enough free space on the phone.", v)
            else -> UpdateState.Failed("ติดตั้งไม่สำเร็จ แอปเดิมและข้อมูลยังอยู่ครบ อย่าลบแอปนะ", "The install failed. Your app and data are safe. Do not uninstall.", v)
        }
    }

    private companion object { const val MAX_SIZE = 200L * 1024 * 1024 }
}
