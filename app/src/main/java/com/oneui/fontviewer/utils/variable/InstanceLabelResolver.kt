package com.oneui.fontviewer.utils.variable

/**
 * يحوّل مفتاح [InstanceLabel] إلى النص الذي يُعرض للمستخدم.
 * تنفّذه طبقة الواجهة (من strings.xml حسب لغة التطبيق) وتمرّره إلى VariableFontAxisExtractor.
 */
fun interface InstanceLabelResolver {
    fun nameOf(label: InstanceLabel): String
}
