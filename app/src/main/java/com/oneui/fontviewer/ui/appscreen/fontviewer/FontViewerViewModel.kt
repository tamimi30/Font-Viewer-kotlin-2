package com.oneui.fontviewer.ui.appscreen.fontviewer

import android.app.Application
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log

import androidx.lifecycle.AndroidViewModel

import com.oneui.fontviewer.data.fontviewer.FontPrefetcher
import com.oneui.fontviewer.data.fontviewer.FontViewerRepository
import com.oneui.fontviewer.utils.variable.InstanceLabelResolver

import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * الواجهة الوحيدة بين FontViewerFragment وطبقة البيانات. يملك الخيط الخلفي الذي تُنفَّذ عليه العمليات الثقيلة
 * (تحميل الخط، نسخه من Uri، قراءة آخر خط)، ويسلّم نتائجها الى الـ Fragment على الخيط الرئيسي عبر [Callback].
 *
 * الـ ViewModel يبقى حياً عند تدوير الشاشة بينما يُعاد إنشاء الـ Fragment، لذلك على كل Callback
 * أن يتأكد أن الـ Fragment ما زال مرتبطاً (isAdded) قبل لمس الواجهة.
 */
class FontViewerViewModel(application: Application) : AndroidViewModel(application) {

    /** يُستدعى دائماً على الخيط الرئيسي بنتيجة العملية الخلفية. */
    fun interface Callback<T> {
        fun onResult(result: T)
    }

    private val repository = FontViewerRepository(application)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCleared() {
        super.onCleared()
        executor.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
    }

    // ───────────────────────── عمليات خلفية ─────────────────────────

    /** يحمّل الخط بمحاوره (انظر FontViewerRepository.loadFont لحالات تحديد قيم المحاور). */
    fun loadFont(
        path: String, ttcIndex: Int, systemFont: Boolean,
        restoreAxisValues: Map<String, Float>?, resetToDefaults: Boolean,
        labels: InstanceLabelResolver, callback: Callback<FontViewerRepository.LoadResult>
    ) {
        // نسخة مستقلة: الخريطة الأصلية يعدّلها الـ Fragment على الخيط الرئيسي بينما نقرؤها نحن في الخلفية
        val restore: Map<String, Float>? = restoreAxisValues?.let { LinkedHashMap(it) }
        runAsync({ repository.loadFont(path, ttcIndex, systemFont, restore, resetToDefaults, labels) }, callback)
    }

    /** يعيد بناء Typeface الخط بقيم المحاور المعطاة. تصل null اذا تعذّر البناء. */
    fun rebuildTypeface(
        path: String, axisValues: Map<String, Float>, ttcIndex: Int,
        systemFont: Boolean, callback: Callback<Typeface?>
    ) {
        val snapshot: Map<String, Float> = LinkedHashMap(axisValues)
        runAsync({ FontViewerRepository.createTypeface(path, File(path), snapshot, ttcIndex, systemFont) }, callback)
    }

    /** ينسخ الخط القادم من Uri ويستخرج بياناته. تصل null اذا فشل النسخ. */
    fun importFont(uri: Uri, fileName: String?, callback: Callback<FontViewerRepository.ImportedFont?>) {
        runAsync({ repository.importFont(uri, fileName) }, callback)
    }

    /** يقرأ آخر خط عُرض. تصل null اذا لم يوجد. */
    fun loadLastViewedFont(callback: Callback<FontViewerRepository.LastViewedFont?>) {
        runAsync({ repository.loadLastViewedFont() }, callback)
    }

    private fun <T> runAsync(work: () -> T, callback: Callback<T>) {
        executor.execute {
            val value: T
            try {
                value = work()
            } catch (t: Throwable) {
                Log.e(TAG, "Background font operation failed", t)
                return@execute
            }
            mainHandler.post { callback.onResult(value) }
        }
    }

    // ───────────────────────── عمليات سريعة على الخيط الرئيسي ─────────────────────────

    fun getRealPathFromUri(uri: Uri): String? {
        return repository.getRealPathFromUri(uri)
    }

    fun resolveOriginalPath(pathOrUri: String?): String? {
        return repository.resolveOriginalPath(pathOrUri)
    }

    fun saveLastViewedFont(path: String, fileName: String?, realName: String?, originalPath: String?) {
        repository.saveLastViewedFont(path, fileName, realName, originalPath)
    }

    fun saveFontAxisValue(axisTag: String, value: Float) {
        repository.saveFontAxisValue(axisTag, value)
    }

    fun saveFontAxisValues(axisValues: Map<String, Float>) {
        repository.saveFontAxisValues(axisValues)
    }

    val previewText: String
        get() = repository.previewText

    fun buildMetadata(
        fontPath: String, originalFontPath: String?, fileName: String?,
        realName: String?, ttcIndex: Int, unknownFontLabel: String
    ): Map<String, String> {
        return repository.buildMetadata(fontPath, originalFontPath, fileName, realName, ttcIndex, unknownFontLabel)
    }

    // ───────────────────────── التجهيز المسبق ─────────────────────────

    fun takePrefetched(localeTags: String?, path: String, ttcIndex: Int, systemFont: Boolean): FontPrefetcher.PrefetchedFont? {
        return FontPrefetcher.take(localeTags, path, ttcIndex, systemFont)
    }

    fun getCachedTypeface(path: String, ttcIndex: Int, systemFont: Boolean): Typeface? {
        return FontPrefetcher.getCachedTypeface(path, ttcIndex, systemFont)
    }

    private companion object {
        const val TAG = "FontViewerViewModel"
    }
}
