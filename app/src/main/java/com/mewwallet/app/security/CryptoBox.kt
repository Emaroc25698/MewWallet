package com.mewwallet.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM with a key that never leaves the Android Keystore. Output is iv(12) + ciphertext. */
class CryptoBox(private val alias: String = "mewwallet_master") {
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun hasKey(): Boolean = store.containsAlias(alias)

    private fun key(create: Boolean): SecretKey {
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create) { "Keystore key is missing" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build(),
            )
            generateKey()
        }
    }

    @Synchronized fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key(create = true))
        return c.iv + c.doFinal(plain)
    }

    @Synchronized fun decrypt(box: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(create = false), GCMParameterSpec(128, box, 0, 12))
        return c.doFinal(box, 12, box.size - 12)
    }
}

/** Creates the database password once and keeps it wrapped by the Keystore. */
class DatabaseKey(private val context: Context, private val box: CryptoBox) {
    private val prefs = context.getSharedPreferences("mew_key", Context.MODE_PRIVATE)

    fun passphrase(databaseName: String): ByteArray {
        val saved = prefs.getString("db", null)
        if (saved != null) return box.decrypt(Base64.decode(saved, Base64.NO_WRAP))
        // Never make a new key over an existing database: that would lock the data away silently.
        check(!context.getDatabasePath(databaseName).exists()) { "Database exists but its key is missing" }
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val hex = raw.joinToString("") { "%02x".format(it.toInt() and 0xFF) }.toByteArray(Charsets.US_ASCII)
        check(prefs.edit().putString("db", Base64.encodeToString(box.encrypt(hex), Base64.NO_WRAP)).commit()) { "Could not store the database key" }
        return hex
    }
}

/** Pictures Mew chose to keep, encrypted inside the app's private storage. */
class ImageVault(context: Context, private val box: CryptoBox) {
    private val dir = File(context.filesDir, "vault").apply { mkdirs() }

    fun save(jpeg: ByteArray): String = (UUID.randomUUID().toString() + ".bin").also { File(dir, it).writeBytes(box.encrypt(jpeg)) }
    fun load(name: String): ByteArray? = File(dir, File(name).name).takeIf { it.isFile }?.let { f -> runCatching { box.decrypt(f.readBytes()) }.getOrNull() }
    fun delete(name: String) { File(dir, File(name).name).delete() }
    fun keepOnly(names: Set<String>) { dir.listFiles()?.filter { it.name !in names }?.forEach { it.delete() } }
}
