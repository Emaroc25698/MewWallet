package com.mewwallet.app.service.ocr

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import com.mewwallet.app.backup.FileProblem
import com.mewwallet.app.backup.readLimited
import com.mewwallet.app.domain.model.BANGKOK
import com.mewwallet.app.domain.model.Bank
import com.mewwallet.app.service.parser.SlipData
import com.mewwallet.app.service.parser.SlipQrParser
import com.mewwallet.app.service.parser.SlipTextParser
import com.mewwallet.app.service.scanner.QrDecoder
import com.mewwallet.app.utils.sha256
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate

class SlipScan(val bitmap: Bitmap, val hash: String, val data: SlipData, val ocrRan: Boolean) {
    fun jpeg(): ByteArray = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}

object ImageLoader {
    private const val MAX_BYTES = 25L * 1024 * 1024

    /** Accepts only content:// images from other apps, capped in size. */
    fun read(context: Context, uri: Uri): ByteArray {
        val bad = FileProblem("เปิดรูปนี้ไม่ได้", "This picture cannot be opened.")
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority == context.packageName || uri.authority.orEmpty().startsWith(context.packageName + ".")) throw bad
        if (context.contentResolver.getType(uri)?.startsWith("image/") != true) throw FileProblem("ไฟล์นี้ไม่ใช่รูปภาพ", "This file is not a picture.")
        return try { context.contentResolver.openInputStream(uri)?.use { it.readLimited(MAX_BYTES) } ?: throw bad }
        catch (_: SecurityException) { throw bad } catch (_: java.io.IOException) { throw bad }
    }

    /** Decodes at most [maxSide] pixels on the long side and applies the EXIF orientation. */
    fun decode(bytes: ByteArray, maxSide: Int = 2400, extraRotation: Int = 0): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) throw FileProblem("อ่านรูปนี้ไม่ได้", "This picture cannot be read.")
        var sample = 1; while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 })
            ?: throw FileProblem("อ่านรูปนี้ไม่ได้", "This picture cannot be read.")
        val turn = runCatching {
            when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90; ExifInterface.ORIENTATION_ROTATE_180 -> 180; ExifInterface.ORIENTATION_ROTATE_270 -> 270; else -> 0
            }
        }.getOrDefault(0)
        val scale = minOf(1f, maxSide.toFloat() / maxOf(b.width, b.height))
        return transform(b, ((turn + extraRotation) % 360).toFloat(), scale)
    }

    fun transform(b: Bitmap, degrees: Float, scale: Float): Bitmap =
        if (degrees == 0f && scale == 1f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(scale, scale); postRotate(degrees) }, true)
}

/** On-device OCR (Tesseract, Thai + English) plus slip QR. Nothing is uploaded. */
class SlipReader(private val context: Context) {
    private val lock = Mutex()

    suspend fun read(bytes: ByteArray, useOcr: Boolean, camera: Boolean): SlipScan = withContext(Dispatchers.Default) {
        lock.withLock {
            var bitmap = ImageLoader.decode(bytes)
            val qr = QrDecoder.decode(bitmap)?.let(SlipQrParser::parse)
            val today = LocalDate.now(BANGKOK)
            if (!useOcr) return@withLock SlipScan(bitmap, sha256(bytes), SlipTextParser.parse("", qr, today).copy(confidence = if (qr != null) 15 else 0), false)
            var best = recognise(bitmap, camera)
            var data = SlipTextParser.parse(best.first, qr, today)
            // Sideways or upside-down photo: try the other directions and keep the most readable one.
            if (camera && best.second < 45 && data.amountSatang == null) {
                for (turn in listOf(90f, 270f, 180f)) {
                    val b = ImageLoader.transform(bitmap, turn, 1f); val r = recognise(b, true)
                    if (r.second > best.second + 5) { best = r; bitmap = b; data = SlipTextParser.parse(r.first, qr, today) }
                    if (best.second >= 60) break
                }
            }
            // Scattered layouts and coloured slips: look again for loose pieces of text when a key fact is missing.
            if (data.amountSatang == null || data.date == null || data.dateFromReference || data.issuer == null) {
                val again = recognise(bitmap, camera, sparse = true)
                data = SlipTextParser.fillBlanks(data, SlipTextParser.parse(again.first, qr, today))
            }
            // With both languages loaded, a large "SCB" can come back as "568". English alone reads headings reliably.
            if (data.issuer == null) {
                val top = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, maxOf(1, bitmap.height / 4))
                val heading = Bank.findIn(recognise(top, camera, sparse = true, language = "eng", width = bitmap.width).first)
                data = SlipTextParser.fillBlanks(data, SlipData(issuer = heading))
            }
            SlipScan(bitmap, sha256(bytes), data, true)
        }
    }

    private fun recognise(source: Bitmap, camera: Boolean, sparse: Boolean = false, language: String = "tha+eng", width: Int = minOf(source.width, source.height)): Pair<String, Int> {
        // Tesseract works best with letters around 30 px tall; that is roughly a 1400 px wide slip.
        val b = ImageLoader.transform(source, 0f, (1400f / width).coerceIn(0.5f, 2f))
        val argb = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        val g = GrayImage.fromArgb(b.width, b.height, argb).forOcr(camera)
        val clean = Bitmap.createBitmap(g.toArgb(), g.width, g.height, Bitmap.Config.ARGB_8888)
        val tess = TessBaseAPI()
        try {
            if (!tess.init(dataPath(), language)) throw FileProblem("เปิดระบบอ่านตัวหนังสือไม่สำเร็จ", "The text reader could not start.")
            tess.setPageSegMode(if (sparse) TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT else TessBaseAPI.PageSegMode.PSM_SINGLE_COLUMN)
            tess.setImage(clean)
            return tess.utF8Text.orEmpty() to tess.meanConfidence()
        } finally { tess.recycle() }
    }

    /** Tesseract needs real files, so the bundled models are copied out once. */
    private fun dataPath(): String {
        val root = File(context.noBackupFilesDir, "tesseract"); val dir = File(root, "tessdata").apply { mkdirs() }
        for (name in listOf("tha.traineddata", "eng.traineddata")) {
            val target = File(dir, name); if (target.length() > 0) continue
            val tmp = File(dir, "$name.tmp")
            context.assets.open("tessdata/$name").use { i -> tmp.outputStream().use { i.copyTo(it) } }
            check(tmp.renameTo(target))
        }
        return root.absolutePath
    }
}
