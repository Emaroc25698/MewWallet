package com.mewwallet.app.service.ocr

import kotlin.math.abs

/** 8-bit grayscale picture with the clean-up steps used before OCR. Plain Kotlin so it can be unit tested. */
class GrayImage(val width: Int, val height: Int, val px: ByteArray) {
    init { require(px.size == width * height) }
    operator fun get(x: Int, y: Int) = px[y * width + x].toInt() and 0xFF

    /** Trims flat margins (screenshots, dark borders). Keeps a small rim and never removes more than 40% per side. */
    fun crop(tolerance: Int = 12): GrayImage {
        fun flatRow(y: Int): Boolean { val a = this[0, y]; for (x in 0 until width step 3) if (abs(this[x, y] - a) > tolerance) return false; return true }
        fun flatCol(x: Int): Boolean { val a = this[x, 0]; for (y in 0 until height step 3) if (abs(this[x, y] - a) > tolerance) return false; return true }
        val mx = width * 2 / 5; val my = height * 2 / 5; val rim = 12
        var t = 0; while (t < my && flatRow(t)) t++
        var b = height - 1; while (height - 1 - b < my && flatRow(b)) b--
        var l = 0; while (l < mx && flatCol(l)) l++
        var r = width - 1; while (width - 1 - r < mx && flatCol(r)) r--
        t = maxOf(0, t - rim); l = maxOf(0, l - rim); b = minOf(height - 1, b + rim); r = minOf(width - 1, r + rim)
        val w = r - l + 1; val h = b - t + 1
        if (w < 50 || h < 50) return this
        val o = ByteArray(w * h)
        for (y in 0 until h) System.arraycopy(px, (y + t) * width + l, o, y * w, w)
        return GrayImage(w, h, o)
    }

    /** Stretches the 1st..99th percentile to the full range. */
    fun stretchContrast(): GrayImage {
        val hist = IntArray(256); for (p in px) hist[p.toInt() and 0xFF]++
        val cut = px.size / 100
        var lo = 0; var s = 0; while (lo < 255 && s + hist[lo] <= cut) s += hist[lo++]
        var hi = 255; s = 0; while (hi > 0 && s + hist[hi] <= cut) s += hist[hi--]
        if (hi - lo < 16) return this
        val lut = ByteArray(256) { (((it - lo) * 255) / (hi - lo)).coerceIn(0, 255).toByte() }
        return GrayImage(width, height, ByteArray(px.size) { lut[px[it].toInt() and 0xFF] })
    }

    /** 3x3 median: removes camera speckle, keeps strokes. */
    fun denoise(): GrayImage {
        val o = px.copyOf(); val v = IntArray(9)
        for (y in 1 until height - 1) for (x in 1 until width - 1) {
            var n = 0
            for (j in -1..1) for (i in -1..1) { val c = this[x + i, y + j]; var k = n++; while (k > 0 && v[k - 1] > c) { v[k] = v[k - 1]; k-- }; v[k] = c }
            o[y * width + x] = v[4].toByte()
        }
        return GrayImage(width, height, o)
    }

    fun sharpen(): GrayImage {
        val o = px.copyOf()
        for (y in 1 until height - 1) for (x in 1 until width - 1) {
            val c = this[x, y]
            o[y * width + x] = (c * 2 - (this[x - 1, y] + this[x + 1, y] + this[x, y - 1] + this[x, y + 1]) / 4).coerceIn(0, 255).toByte()
        }
        return GrayImage(width, height, o)
    }

    /** Light text on a dark slip reads better inverted. */
    fun normalisePolarity(): GrayImage {
        var sum = 0L; for (p in px) sum += p.toInt() and 0xFF
        return if (sum / px.size >= 100) this else GrayImage(width, height, ByteArray(px.size) { (255 - (px[it].toInt() and 0xFF)).toByte() })
    }

    /** [camera] adds noise removal and sharpening, which only hurt a clean screenshot. */
    fun forOcr(camera: Boolean): GrayImage = crop().normalisePolarity().stretchContrast().let { if (camera) it.denoise().sharpen() else it }

    fun toArgb(): IntArray = IntArray(px.size) { val v = px[it].toInt() and 0xFF; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }

    companion object {
        fun fromArgb(w: Int, h: Int, argb: IntArray) = GrayImage(w, h, ByteArray(argb.size) {
            val c = argb[it]; ((((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000).toByte()
        })
    }
}
