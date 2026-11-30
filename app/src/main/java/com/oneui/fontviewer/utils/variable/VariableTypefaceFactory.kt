package com.oneui.fontviewer.utils.variable

import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.util.Log
import java.io.File

/**
 * Creates Typeface instances for variable fonts by applying axis values
 * (font-variation-settings).
 */
object VariableTypefaceFactory {

    private const val TAG = "VariableTypefaceFactory"

    /**
     * يبني نص إعدادات تنويع الخط (font-variation-settings) من خريطة قيم المحاور،
     * بالصيغة التي يتوقعها Font.Builder.setFontVariationSettings في اندرويد، مثل:
     * "'wght' 700, 'wdth' 100, 'GRAD' 50, 'ROND' 100, 'ital' 1, 'MONO' 1"
     */
    @JvmStatic
    fun buildVariationSettingsString(axisValues: Map<String, Float>?): String {
        if (axisValues == null || axisValues.isEmpty()) {
            return ""
        }

        val builder = StringBuilder()
        for ((key, value) in axisValues) {
            if (builder.isNotEmpty()) {
                builder.append(", ")
            }
            builder.append("'").append(key).append("' ").append(value)
        }

        return builder.toString()
    }

    /**
     * ينشئ Typeface بتطبيق عدة محاور دفعة واحدة (وزن، عرض، ميل، تدرج، استدارة، تباعد أحادي...)،
     * ويدعم أي عدد من المحاور معاً.
     */
    @JvmStatic
    fun createTypefaceWithAxes(fontFile: File, axisValues: Map<String, Float>?, ttcIndex: Int): Typeface? {
        try {
            val fontBuilder = Font.Builder(fontFile)

            if (ttcIndex > 0) {
                fontBuilder.setTtcIndex(ttcIndex)
                Log.d(TAG, "Set TTC index: $ttcIndex")
            }

            val variationSettings = buildVariationSettingsString(axisValues)
            if (variationSettings.isNotEmpty()) {
                fontBuilder.setFontVariationSettings(variationSettings)
                Log.d(TAG, "Set variation settings: $variationSettings")
            }

            val font = fontBuilder.build()

            val fallbackBuilder =
                Typeface.CustomFallbackBuilder(
                    FontFamily.Builder(font).build()
                )

            val result = fallbackBuilder.build()
            Log.d(TAG, "Successfully created variable Typeface with axes: $axisValues" +
                       ", ttcIndex: $ttcIndex")

            return result

        } catch (e: Exception) {
            Log.e(TAG, "Failed to create variable Typeface with axes: $axisValues" +
                       ", ttcIndex: $ttcIndex", e)

            return try {
                Typeface.createFromFile(fontFile)
            } catch (ex: Exception) {
                null
            }
        }
    }
}
