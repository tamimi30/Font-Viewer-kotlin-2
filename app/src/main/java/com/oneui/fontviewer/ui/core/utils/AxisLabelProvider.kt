package com.oneui.fontviewer.ui.core.utils

import android.content.Context

import com.oneui.fontviewer.R
import com.oneui.fontviewer.utils.variable.InstanceLabel
import com.oneui.fontviewer.utils.variable.InstanceLabelResolver

/**
 * يقرأ أسماء قيم محاور الخط المتغير من strings.xml حسب لغة الـ Context الممرَّر
 * (يجب أن يكون Context الشاشة لا Context التطبيق، حتى تُطبَّق لغة التطبيق المختارة).
 */
class AxisLabelProvider private constructor(private val context: Context) : InstanceLabelResolver {

    override fun nameOf(label: InstanceLabel): String {
        return when (label) {
            InstanceLabel.WEIGHT_THIN        -> context.getString(R.string.font_info_weight_thin)
            InstanceLabel.WEIGHT_EXTRA_LIGHT -> context.getString(R.string.font_info_weight_extra_light)
            InstanceLabel.WEIGHT_LIGHT       -> context.getString(R.string.font_info_weight_light)
            InstanceLabel.WEIGHT_REGULAR     -> context.getString(R.string.font_info_weight_regular)
            InstanceLabel.WEIGHT_MEDIUM      -> context.getString(R.string.font_info_weight_medium)
            InstanceLabel.WEIGHT_SEMI_BOLD   -> context.getString(R.string.font_info_weight_semi_bold)
            InstanceLabel.WEIGHT_BOLD        -> context.getString(R.string.font_info_weight_bold)
            InstanceLabel.WEIGHT_EXTRA_BOLD  -> context.getString(R.string.font_info_weight_extra_bold)
            InstanceLabel.WEIGHT_BLACK       -> context.getString(R.string.font_info_weight_black)

            InstanceLabel.WIDTH_CONDENSED    -> context.getString(R.string.font_info_width_condensed)
            InstanceLabel.WIDTH_NORMAL       -> context.getString(R.string.font_info_width_normal)
            InstanceLabel.WIDTH_EXPANDED     -> context.getString(R.string.font_info_width_expanded)

            InstanceLabel.ITALIC_UPRIGHT     -> context.getString(R.string.font_info_italic_upright)
            InstanceLabel.ITALIC_ITALIC      -> context.getString(R.string.font_info_axis_italic)

            InstanceLabel.GRADE_LOW          -> context.getString(R.string.font_info_grade_low)
            InstanceLabel.GRADE_HIGH         -> context.getString(R.string.font_info_grade_high)

            InstanceLabel.ROUNDNESS_SHARP    -> context.getString(R.string.font_info_roundness_sharp)
            InstanceLabel.ROUNDNESS_ROUNDED  -> context.getString(R.string.font_info_roundness_rounded)

            InstanceLabel.MONOSPACE_PROPORTIONAL -> context.getString(R.string.font_info_monospace_proportional)
            InstanceLabel.MONOSPACE_MONOSPACED   -> context.getString(R.string.font_info_monospace_monospaced)
        }
    }

    companion object {

        @JvmStatic
        fun of(context: Context): InstanceLabelResolver {
            return AxisLabelProvider(context)
        }

        /**
         * وسوم لغة الـ Context الحالية، تُستخدم في مفتاح التجهيز المسبق لأن أسماء قيم المحاور تتغير بتغير اللغة.
         */
        @JvmStatic
        fun localeTagsOf(context: Context): String {
            return context.resources.configuration.locales.toLanguageTags()
        }
    }
}
