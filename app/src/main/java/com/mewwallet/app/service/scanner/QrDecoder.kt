package com.mewwallet.app.service.scanner

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer

object QrDecoder {
    fun decode(b: Bitmap): String? {
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        val source = RGBLuminanceSource(b.width, b.height, px)
        val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true)
        for (bin in listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))) {
            try { return MultiFormatReader().decode(BinaryBitmap(bin), hints).text } catch (_: NotFoundException) { }
        }
        return null
    }
}
