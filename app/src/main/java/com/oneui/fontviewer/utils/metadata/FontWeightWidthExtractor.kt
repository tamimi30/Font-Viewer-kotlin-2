package com.oneui.fontviewer.utils.metadata

import android.util.Log

import java.io.File
import java.io.RandomAccessFile

object FontWeightWidthExtractor {

    private const val TAG = "FontWeightWidthExtractor"


    // الصيغة المخزّنة: "وزن|عرض|متغير" (مثل 400|5|1)، ولا تتغير بتغير لغة التطبيق
    private const val RAW_SEPARATOR = "|"


    @JvmStatic
    fun extract(fontFile: File?, ttcIndex: Int): String? {
        if (fontFile == null || !fontFile.exists() || !fontFile.canRead()) {
            return null
        }
        try {
            val ww = readWeightWidth(fontFile, ttcIndex) ?: return null

            val hasWeight = ww[0] > 0
            val hasWidth = hasWidthName(ww[1])
            if (!hasWeight && !hasWidth) return null

            val isVF = isVariableFont(fontFile, ttcIndex)

            return "${ww[0]}$RAW_SEPARATOR${ww[1]}$RAW_SEPARATOR${if (isVF) "1" else "0"}"

        } catch (e: Exception) {
            Log.w(TAG, "extract() failed for ${fontFile.name}: ${e.message}")
            return null
        }
    }

    /**
     * الصيغة المخزّنة بعد تحليلها: فئة الوزن وفئة العرض (من جدول OS/2) وهل الخط متغير.
     * تحويلها لنص معروض حسب لغة التطبيق يتم في طبقة الواجهة (FontLabelFormatter).
     */
    class ParsedLabel internal constructor(
        // @JvmField للحفاظ على الوصول المباشر للحقول من كود Java (parsed.weightClass ...)
        @JvmField val weightClass: Int,
        @JvmField val widthClass: Int,
        @JvmField val variable: Boolean
    )

    // تحليل الصيغة المخزّنة. أي نص لا يطابق الصيغة (مثل النصوص القديمة المخزّنة سابقاً) يُعاد null
    @JvmStatic
    fun parse(raw: String?): ParsedLabel? {
        if (raw.isNullOrEmpty()) return null

        val parts = raw.split("|")
        if (parts.size != 3) return null

        val weightClass: Int
        val widthClass: Int
        try {
            weightClass = parts[0].toInt()
            widthClass = parts[1].toInt()
        } catch (e: NumberFormatException) {
            return null
        }

        return ParsedLabel(weightClass, widthClass, "1" == parts[2])
    }

    private fun readWeightWidth(fontFile: File, ttcIndex: Int): IntArray? {
        var raf: RandomAccessFile? = null
        try {
            raf = RandomAccessFile(fontFile, "r")
            val fontOffset = resolveFontOffset(raf, ttcIndex)
            if (fontOffset < 0) return null

            raf.seek(fontOffset + 4)
            val numTables = raf.readUnsignedShort()
            raf.skipBytes(6)

            var os2Offset = -1L
            for (i in 0 until numTables) {
                val tag = ByteArray(4)
                raf.read(tag)
                val t = String(tag, Charsets.ISO_8859_1)
                raf.skipBytes(4)
                val off = raf.readInt().toLong() and 0xFFFFFFFFL
                raf.skipBytes(4)

                if ("OS/2" == t) {
                    os2Offset = off
                    break
                }
            }

            if (os2Offset < 0) return null

            raf.seek(os2Offset + 2)
            raf.skipBytes(2)
            val weightClass = raf.readUnsignedShort()
            val widthClass = raf.readUnsignedShort()

            return intArrayOf(weightClass, widthClass)

        } catch (e: Exception) {
            Log.w(TAG, "readWeightWidth failed: ${e.message}")
            return null
        } finally {
            if (raf != null) try { raf.close() } catch (ignored: Exception) {}
        }
    }


    private fun isVariableFont(fontFile: File, ttcIndex: Int): Boolean {
        var raf: RandomAccessFile? = null
        try {
            raf = RandomAccessFile(fontFile, "r")
            val fontOffset = resolveFontOffset(raf, ttcIndex)
            if (fontOffset < 0) return false

            raf.seek(fontOffset + 4)
            val numTables = raf.readUnsignedShort()
            raf.skipBytes(6)

            for (i in 0 until numTables) {
                val tag = ByteArray(4)
                raf.read(tag)
                val t = String(tag, Charsets.ISO_8859_1)
                raf.skipBytes(12)

                if ("fvar" == t) return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "isVariableFont check failed: ${e.message}")
        } finally {
            if (raf != null) try { raf.close() } catch (ignored: Exception) {}
        }
        return false
    }


    private fun resolveFontOffset(raf: RandomAccessFile, ttcIndex: Int): Long {
        raf.seek(0)
        val hdr = ByteArray(4)
        raf.read(hdr)
        val tag = String(hdr, Charsets.US_ASCII)

        if ("ttcf" == tag) {
            raf.skipBytes(4)
            val numFonts = readUInt32(raf)
            if (ttcIndex < 0 || ttcIndex >= numFonts) return -1
            raf.seek(12 + ttcIndex.toLong() * 4)
            return readUInt32(raf)
        }
        return 0L
    }

    private fun readUInt32(raf: RandomAccessFile): Long {
        val b = ByteArray(4)
        raf.read(b)
        return ((b[0].toLong() and 0xFF) shl 24) or ((b[1].toLong() and 0xFF) shl 16) or
                ((b[2].toLong() and 0xFF) shl 8) or (b[3].toLong() and 0xFF)
    }

    private fun hasWidthName(d: Int): Boolean {
        return d in 1..9 && d != 5
    }
}
