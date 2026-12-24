package com.mewwallet.app.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.mewwallet.app.service.parser.Field
import com.mewwallet.app.service.parser.StatementParser
import com.mewwallet.app.service.parser.StatementResult
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayInputStream

sealed interface LoadedStatement {
    data class Table(val rows: List<List<String>>, val header: Int, val map: Map<Field, Int>) : LoadedStatement
    data class Ready(val result: StatementResult) : LoadedStatement
}

object StatementLoader {
    fun load(c: Context, uri: Uri, password: String): LoadedStatement {
        val name = c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty().lowercase()
        val bytes = c.contentResolver.openInputStream(uri)?.use { it.readLimited(30L * 1024 * 1024) } ?: throw FileProblem("เปิดไฟล์ไม่ได้", "Cannot open this file.")
        fun starts(vararg b: Int) = bytes.size >= b.size && b.indices.all { bytes[it] == b[it].toByte() }
        return when {
            starts(0x25, 0x50, 0x44, 0x46) -> pdf(c, bytes, password)
            starts(0x50, 0x4B) -> table(Xlsx.read(ByteArrayInputStream(bytes)))
            starts(0xD0, 0xCF, 0x11, 0xE0) -> throw FileProblem("ไฟล์นี้เป็น .xls รุ่นเก่าหรือมีรหัสผ่าน กรุณาบันทึกเป็น .xlsx หรือ .csv ก่อน", "Old or password-protected Excel file. Save it as .xlsx or .csv first.")
            name.endsWith(".csv") || name.endsWith(".txt") || bytes.none { it == 0.toByte() } -> table(Csv.read(bytes))
            else -> throw FileProblem("ยังไม่รองรับไฟล์ชนิดนี้ ใช้ได้กับ CSV, XLSX และ PDF ที่มีข้อความ", "Unsupported file. Use CSV, XLSX or a text PDF.")
        }
    }

    private fun table(rows: List<List<String>>): LoadedStatement {
        if (rows.size < 2) throw FileProblem("ไม่พบรายการในไฟล์นี้", "No rows found in this file.")
        val (h, m) = StatementParser.guess(rows)
        return LoadedStatement.Table(rows, h, m)
    }

    private fun pdf(c: Context, bytes: ByteArray, password: String): LoadedStatement {
        PDFBoxResourceLoader.init(c.applicationContext)
        val text = try { PDDocument.load(bytes, password).use { d -> PDFTextStripper().apply { sortByPosition = true }.getText(d) } }
        catch (_: InvalidPasswordException) { throw FileProblem("PDF นี้มีรหัสผ่าน กรอกรหัสแล้วเลือกไฟล์อีกครั้ง (แอปไม่เก็บรหัสไว้)", "This PDF needs its password. Enter it and choose the file again. It is not stored.") }
        catch (_: java.io.IOException) { throw FileProblem("PDF นี้เสียหายหรืออ่านไม่ได้", "This PDF is damaged or unreadable.") }
        if (text.isBlank()) throw FileProblem("PDF นี้เป็นภาพสแกน ไม่มีข้อความให้อ่าน ลองใช้ CSV หรือ XLSX แทน", "This PDF is a scan without text. Try CSV or XLSX.")
        val r = StatementParser.readPdfText(text)
        if (r.rows.isEmpty()) throw FileProblem("ยังอ่านรูปแบบ PDF ของธนาคารนี้ไม่ได้ ลองใช้ CSV หรือ XLSX แทน", "This bank's PDF layout is not readable yet. Try CSV or XLSX.")
        return LoadedStatement.Ready(r)
    }
}
