package com.mewwallet.app.backup

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.SAXParserFactory

class FileProblem(val thai: String, val english: String) : Exception(english)

object Csv {
    /** UTF-8 with BOM, so Excel shows Thai correctly. */
    fun write(rows: List<List<String>>): ByteArray =
        ("\uFEFF" + rows.joinToString("\r\n") { r -> r.joinToString(",") { cell(it) } } + "\r\n").toByteArray(Charsets.UTF_8)

    private fun cell(v: String): String {
        // Text starting with = + - @ would run as a formula in spreadsheet apps. Plain numbers are fine.
        val risky = v.isNotEmpty() && v[0] in "=+-@\t\r" && !Regex("[+-]?\\d+(\\.\\d+)?").matches(v)
        val s = if (risky) "'$v" else v
        return if (s.any { it in ",\"\n\r" }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    fun read(bytes: ByteArray): List<List<String>> {
        val text = decode(bytes).removePrefix("\uFEFF")
        val head = text.lineSequence().take(20).joinToString("\n")
        val sep = listOf(',', ';', '\t', '|').maxByOrNull { c -> head.count { it == c } } ?: ','
        val rows = mutableListOf<List<String>>(); var row = mutableListOf<String>(); val sb = StringBuilder(); var q = false; var i = 0
        fun endCell() { row.add(sb.toString().trim()); sb.setLength(0) }
        fun endRow() { endCell(); if (row.any { it.isNotEmpty() }) rows.add(row); row = mutableListOf() }
        while (i < text.length) {
            val c = text[i]
            when {
                q && c == '"' && text.getOrNull(i + 1) == '"' -> { sb.append('"'); i++ }
                c == '"' && (q || sb.isBlank()) -> { if (!q) sb.setLength(0); q = !q }
                q -> sb.append(c)
                c == sep -> endCell()
                c == '\n' -> endRow()
                c != '\r' -> sb.append(c)
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    /** Thai bank files are UTF-8 or the older TIS-620 code page. */
    private fun decode(b: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString()
    } catch (_: java.nio.charset.CharacterCodingException) {
        String(b, if (Charset.isSupported("x-windows-874")) Charset.forName("x-windows-874") else Charset.forName("TIS-620"))
    }
}

/** Minimal, dependency-free .xlsx support: enough for tables of text and numbers. */
object Xlsx {
    sealed interface Cell { data class Text(val v: String) : Cell; data class Number(val v: String) : Cell }

    fun write(sheets: List<Pair<String, List<List<Cell>>>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun put(name: String, s: String) { z.putNextEntry(ZipEntry(name)); z.write(s.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            val h = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
            put("[Content_Types].xml", h + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
                sheets.indices.joinToString("") { "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" } + "</Types>")
            put("_rels/.rels", h + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            put("xl/workbook.xml", h + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>" +
                sheets.mapIndexed { i, s -> "<sheet name=\"${esc(s.first)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") + "</sheets></workbook>")
            put("xl/_rels/workbook.xml.rels", h + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                sheets.indices.joinToString("") { "<Relationship Id=\"rId${it + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>" } +
                "<Relationship Id=\"rId${sheets.size + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>")
            put("xl/styles.xml", h + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Tahoma\"/></font><font><b/><sz val=\"11\"/><name val=\"Tahoma\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"3\"><xf xfId=\"0\"/><xf numFmtId=\"4\" xfId=\"0\" applyNumberFormat=\"1\"/><xf fontId=\"1\" xfId=\"0\" applyFont=\"1\"/></cellXfs></styleSheet>")
            sheets.forEachIndexed { i, (_, rows) ->
                val width = rows.maxOfOrNull { it.size } ?: 1
                put("xl/worksheets/sheet${i + 1}.xml", h + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols><col min=\"1\" max=\"$width\" width=\"18\" customWidth=\"1\"/></cols><sheetData>" +
                    rows.mapIndexed { r, row -> "<row r=\"${r + 1}\">" + row.mapIndexed { c, v ->
                        val ref = column(c) + (r + 1)
                        when (v) {
                            is Cell.Number -> "<c r=\"$ref\" s=\"1\"><v>${v.v}</v></c>"
                            is Cell.Text -> "<c r=\"$ref\" t=\"inlineStr\"${if (r == 0) " s=\"2\"" else ""}><is><t xml:space=\"preserve\">${esc(v.v)}</t></is></c>"
                        }
                    }.joinToString("") + "</row>" }.joinToString("") + "</sheetData></worksheet>")
            }
        }
        return out.toByteArray()
    }

    private fun column(i: Int): String = if (i < 26) ('A' + i).toString() else column(i / 26 - 1) + ('A' + i % 26)
    private fun esc(s: String) = s.filter { it >= ' ' || it == '\n' || it == '\t' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private const val MAX_ENTRY = 40L * 1024 * 1024

    /** Reads the first sheet as text. */
    fun read(input: InputStream): List<List<String>> {
        val parts = HashMap<String, ByteArray>()
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name == "xl/sharedStrings.xml" || e.name.startsWith("xl/worksheets/sheet")) parts[e.name] = z.readLimited(MAX_ENTRY)
            }
        }
        val shared = parts["xl/sharedStrings.xml"]?.let(::sharedStrings).orEmpty()
        val sheet = parts.keys.filter { it.startsWith("xl/worksheets/sheet") }.minWithOrNull(compareBy({ it.length }, { it }))
            ?: throw FileProblem("ไม่พบตารางในไฟล์ Excel นี้ (รองรับเฉพาะ .xlsx)", "No sheet found. Only .xlsx is supported.")
        val rows = mutableListOf<List<String>>()
        parse(parts.getValue(sheet), object : DefaultHandler() {
            var row = sortedMapOf<Int, String>(); var col = 0; var type = ""; val sb = StringBuilder(); var on = false
            override fun startElement(u: String?, l: String?, q: String, a: Attributes) { when (local(q)) {
                "row" -> { row = sortedMapOf(); col = -1 }
                "c" -> { type = a.getValue("t").orEmpty(); col = a.getValue("r")?.let(::index) ?: (col + 1); sb.setLength(0) }
                "v", "t" -> on = true
            } }
            override fun characters(ch: CharArray, s: Int, n: Int) { if (on) sb.append(ch, s, n) }
            override fun endElement(u: String?, l: String?, q: String) { when (local(q)) {
                "v", "t" -> on = false
                "c" -> if (sb.isNotEmpty()) row[col] = (if (type == "s") shared.getOrNull(sb.toString().toIntOrNull() ?: -1).orEmpty() else sb.toString()).trim()
                "row" -> if (row.isNotEmpty()) rows += List(row.lastKey() + 1) { row[it].orEmpty() }
            } }
        })
        return rows
    }

    private fun sharedStrings(b: ByteArray): List<String> {
        val out = mutableListOf<String>()
        parse(b, object : DefaultHandler() {
            val sb = StringBuilder(); var on = false; var phonetic = false
            override fun startElement(u: String?, l: String?, q: String, a: Attributes) { when (local(q)) { "si" -> sb.setLength(0); "rPh" -> phonetic = true; "t" -> on = !phonetic } }
            override fun characters(ch: CharArray, s: Int, n: Int) { if (on) sb.append(ch, s, n) }
            override fun endElement(u: String?, l: String?, q: String) { when (local(q)) { "t" -> on = false; "rPh" -> phonetic = false; "si" -> out += sb.toString() } }
        })
        return out
    }

    private fun local(q: String) = q.substringAfter(':')
    private fun index(ref: String) = ref.takeWhile { it.isLetter() }.fold(0) { a, c -> a * 26 + (c.uppercaseChar() - 'A' + 1) }.minus(1).coerceIn(0, 200)
    private fun parse(b: ByteArray, h: DefaultHandler) {
        if (String(b, 0, minOf(b.size, 2048), Charsets.ISO_8859_1).contains("<!DOCTYPE")) throw FileProblem("ไฟล์นี้มีรูปแบบที่ไม่ปลอดภัย", "Unsafe XML in this file.")
        SAXParserFactory.newInstance().newSAXParser().parse(InputSource(ByteArrayInputStream(b)), h)
    }
}

/** Stops zip bombs and oversized files. */
fun InputStream.readLimited(max: Long): ByteArray {
    val out = ByteArrayOutputStream(); val buf = ByteArray(16 * 1024); var total = 0L
    while (true) {
        val n = read(buf); if (n < 0) break
        total += n
        if (total > max) throw FileProblem("ไฟล์ใหญ่เกินไป", "This file is too large.")
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
