package com.oneui.fontviewer.ui.core.utils

import android.content.Context

import com.oneui.fontviewer.R
import com.oneui.fontviewer.utils.metadata.FontWeightWidthExtractor

/**
 * يحوّل تسمية الوزن/العرض المخزّنة (مثل 400|5|1) إلى نص يُعرض للمستخدم حسب لغة التطبيق.
 * استخراج الصيغة من ملف الخط يتم في FontWeightWidthExtractor، أما النصوص المعروضة فمكانها هنا مع بقية الواجهة.
 */
object FontLabelFormatter {

    private const val VF_PREFIX = "VF"

    // تحويل الصيغة المخزّنة لنص يُعرض حسب لغة التطبيق. أي نص لا يطابق الصيغة
    // (مثل النصوص القديمة المخزّنة سابقاً) يُعاد كما هو
    @JvmStatic
    fun formatLabel(context: Context, raw: String?): String? {
        if (raw.isNullOrEmpty()) return raw

        val parsed = FontWeightWidthExtractor.parse(raw) ?: return raw

        val label = buildLabel(getWeightName(context, parsed.weightClass), getWidthName(context, parsed.widthClass))
            ?: return null

        return if (parsed.variable) "$VF_PREFIX • $label" else label
    }

    private fun buildLabel(weight: String?, width: String?): String? {
        val hasWeight = !weight.isNullOrEmpty()
        val hasWidth = !width.isNullOrEmpty()
        if (!hasWeight && !hasWidth) return null
        if (!hasWeight) return width
        if (!hasWidth) return weight
        return "$weight • $width"
    }


    @JvmStatic
    fun getWeightName(context: Context, w: Int): String? {
        if (w <= 0) return null

        return when (w) {
            100 -> context.getString(R.string.font_info_weight_thin)
            200 -> context.getString(R.string.font_info_weight_extra_light)
            300 -> context.getString(R.string.font_info_weight_light)
            400 -> context.getString(R.string.font_info_weight_regular)
            500 -> context.getString(R.string.font_info_weight_medium)
            600 -> context.getString(R.string.font_info_weight_semi_bold)
            700 -> context.getString(R.string.font_info_weight_bold)
            800 -> context.getString(R.string.font_info_weight_extra_bold)
            900 -> context.getString(R.string.font_info_weight_black)
            else -> context.getString(R.string.font_info_weight_other, w)
        }
    }

    @JvmStatic
    fun getWidthName(context: Context, d: Int): String? {
        return when (d) {
            1 -> context.getString(R.string.font_info_width_ultra_condensed)
            2 -> context.getString(R.string.font_info_width_extra_condensed)
            3 -> context.getString(R.string.font_info_width_condensed)
            4 -> context.getString(R.string.font_info_width_semi_condensed)
            5 -> null
            6 -> context.getString(R.string.font_info_width_semi_expanded)
            7 -> context.getString(R.string.font_info_width_expanded)
            8 -> context.getString(R.string.font_info_width_extra_expanded)
            9 -> context.getString(R.string.font_info_width_ultra_expanded)
            else -> null
        }
    }
}
