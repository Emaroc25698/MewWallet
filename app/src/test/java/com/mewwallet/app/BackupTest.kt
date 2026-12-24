package com.mewwallet.app

import com.mewwallet.app.backup.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class BackupTest {
    private val pw = "mew-password".toCharArray()
    private val data = BackupPayload(1, 42, listOf(TableDump("accounts", listOf("id", "name", "bank"), listOf(listOf(1L, "กสิกร ♡", null), listOf(Long.MIN_VALUE, "", "x")))))
    private val file = BackupCodec.encrypt(data, pw, 1_000)

    @Test fun roundTrip() = assertEquals(data, BackupCodec.decrypt(file, pw))
    @Test fun contentsAreNotReadable() = assertFalse(String(file, Charsets.UTF_8).contains("กสิกร"))
    @Test fun twoBackupsDiffer() = assertFalse(file.contentEquals(BackupCodec.encrypt(data, pw, 1_000)))

    @Test fun wrongPasswordAndDamageAreRejected() {
        fun fails(b: ByteArray, p: CharArray = pw) = try { BackupCodec.decrypt(b, p); fail("accepted") } catch (_: FileProblem) { }
        fails(file, "wrong-password".toCharArray()); fails(ByteArray(0)); fails("hello world, not a backup at all......................".toByteArray()); fails(file.copyOf(file.size - 5))
        for (i in intArrayOf(4, 6, 12, 30, 40, file.size - 1)) fails(file.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() })
    }

    @Test fun csvIsThaiSafeAndFormulaSafe() {
        val rows = listOf(listOf("วันที่", "จำนวน"), listOf("กาแฟ, \"เย็น\"", "-120.00"), listOf("=HYPERLINK(1)", "a\nb"))
        val b = Csv.write(rows); assertArrayEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()), b.copyOf(3))
        val back = Csv.read(b); assertEquals(rows[1], back[1]); assertEquals("'=HYPERLINK(1)", back[2][0]); assertEquals("a\nb", back[2][1])
        assertEquals("วันที่", Csv.read("วันที่;เงิน\n1;2".toByteArray(charset("x-windows-874")))[0][0])
    }

    @Test fun xlsxRoundTrip() {
        val b = Xlsx.write(listOf("รายการ" to listOf(listOf(Xlsx.Cell.Text("ชื่อ"), Xlsx.Cell.Text("บาท")), listOf(Xlsx.Cell.Text("<a> & \"b\""), Xlsx.Cell.Number("1500.00")))))
        System.getProperty("xlsx.out")?.let { java.io.File(it).writeBytes(b) }
        assertEquals(listOf(listOf("ชื่อ", "บาท"), listOf("<a> & \"b\"", "1500.00")), Xlsx.read(ByteArrayInputStream(b)))
    }
}
