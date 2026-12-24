package com.mewwallet.app.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class TableDump(val name: String, val columns: List<String>, val rows: List<List<Any?>>)
data class BackupPayload(val schemaVersion: Int, val createdAt: Long, val tables: List<TableDump>)

/**
 * File = "MEWB" | format 1 | iterations | salt(16) | iv(12) | AES-256-GCM(gzip(payload)).
 * The key comes only from the backup password, so a new phone can restore it. The header is authenticated,
 * so a damaged or edited file is rejected before anything in the database is touched.
 */
object BackupCodec {
    private val MAGIC = "MEWB".toByteArray(Charsets.US_ASCII)
    private const val FORMAT = 1
    const val DEFAULT_ITERATIONS = 310_000
    const val MIN_PASSWORD = 8
    private const val HEADER = 4 + 1 + 4 + 16 + 12
    private const val MAX_PLAIN = 200L * 1024 * 1024

    fun encrypt(p: BackupPayload, password: CharArray, iterations: Int = DEFAULT_ITERATIONS): ByteArray {
        require(password.size >= MIN_PASSWORD)
        val rnd = SecureRandom(); val salt = ByteArray(16).also(rnd::nextBytes); val iv = ByteArray(12).also(rnd::nextBytes)
        val header = ByteArrayOutputStream().also { b -> DataOutputStream(b).apply { write(MAGIC); writeByte(FORMAT); writeInt(iterations); write(salt); write(iv) } }.toByteArray()
        val plain = ByteArrayOutputStream().also { b -> DataOutputStream(GZIPOutputStream(b)).use { write(it, p) } }.toByteArray()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv)); c.updateAAD(header)
        return header + c.doFinal(plain)
    }

    fun decrypt(file: ByteArray, password: CharArray): BackupPayload {
        if (file.size < HEADER + 16 || !file.copyOf(4).contentEquals(MAGIC)) throw FileProblem("ไฟล์นี้ไม่ใช่ไฟล์สำรองของ MewWallet", "This is not a MewWallet backup.")
        val d = DataInputStream(ByteArrayInputStream(file)).apply { skipBytes(4) }
        if (d.readUnsignedByte() != FORMAT) throw FileProblem("ไฟล์สำรองมาจากแอปเวอร์ชันใหม่กว่า กรุณาอัปเดตแอป", "This backup comes from a newer app version.")
        val it = d.readInt()
        if (it !in 1_000..5_000_000) throw damaged()
        val salt = ByteArray(16).also(d::readFully); val iv = ByteArray(12).also(d::readFully)
        val plain = try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(password, salt, it), GCMParameterSpec(128, iv)); c.updateAAD(file.copyOf(HEADER))
            c.doFinal(file, HEADER, file.size - HEADER)
        } catch (_: GeneralSecurityException) { throw damaged() }
        return try { DataInputStream(ByteArrayInputStream(GZIPInputStream(ByteArrayInputStream(plain)).readLimited(MAX_PLAIN))).use(::read) } catch (_: IOException) { throw damaged() }
    }

    private fun damaged() = FileProblem("เปิดไฟล์ไม่ได้: รหัสผ่านไม่ถูกต้องหรือไฟล์เสียหาย ข้อมูลเดิมยังอยู่ครบ", "Wrong password or damaged file. Your current data is untouched.")

    private fun key(pw: CharArray, salt: ByteArray, it: Int): SecretKeySpec {
        val spec = PBEKeySpec(pw, salt, it, 256)
        try { return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES") } finally { spec.clearPassword() }
    }

    private fun str(o: DataOutputStream, s: String) { val b = s.toByteArray(Charsets.UTF_8); o.writeInt(b.size); o.write(b) }
    private fun str(i: DataInputStream): String {
        val n = i.readInt(); if (n < 0 || n > i.available()) throw EOFException()
        return String(ByteArray(n).also(i::readFully), Charsets.UTF_8)
    }

    private fun write(o: DataOutputStream, p: BackupPayload) {
        o.writeInt(p.schemaVersion); o.writeLong(p.createdAt); o.writeInt(p.tables.size)
        for (t in p.tables) {
            str(o, t.name); o.writeInt(t.columns.size); t.columns.forEach { str(o, it) }; o.writeInt(t.rows.size)
            for (r in t.rows) { require(r.size == t.columns.size); for (v in r) when (v) {
                null -> o.writeByte(0)
                is Long -> { o.writeByte(1); o.writeLong(v) }
                is String -> { o.writeByte(2); str(o, v) }
                else -> error("Unsupported value")
            } }
        }
    }

    private fun read(i: DataInputStream): BackupPayload {
        val v = i.readInt(); val at = i.readLong(); val n = i.readInt(); if (n !in 0..100) throw EOFException()
        return BackupPayload(v, at, List(n) {
            val name = str(i); val cc = i.readInt(); if (cc !in 1..200) throw EOFException()
            val cols = List(cc) { str(i) }; val rc = i.readInt(); if (rc < 0) throw EOFException()
            val rows = ArrayList<List<Any?>>()
            repeat(rc) { rows += List(cc) { when (i.readByte().toInt()) { 0 -> null; 1 -> i.readLong(); 2 -> str(i); else -> throw IOException() } } }
            TableDump(name, cols, rows)
        })
    }
}
