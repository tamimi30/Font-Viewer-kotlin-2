package com.oneui.fontviewer.ui.appscreen.fontviewer

import android.app.Application

import androidx.lifecycle.AndroidViewModel

import com.oneui.fontviewer.data.translation.TranslationRepository

/**
 * الواجهة الوحيدة بين FontViewerActivity ومسار ترجمة بيانات الخط الوصفية.
 */
class FontTranslationViewModel(application: Application) : AndroidViewModel(application) {

    /**
     * نتيجة الترجمة. قد تصل من خيط خلفي، فعلى المستدعي الانتقال للخيط الرئيسي قبل لمس الواجهة.
     */
    interface Callback {
        fun onComplete(translatedData: Map<String, String>)

        /** error هو NO_INTERNET أو API_ERROR أو رسالة خطأ أخرى. */
        fun onFailed(error: String?)
    }

    private val repository = TranslationRepository(application)

    val isTranslationEnabled: Boolean
        get() = repository.isTranslationEnabled()

    fun translateMetadata(metadata: Map<String, String>, callback: Callback) {
        repository.translateMetadata(metadata, object : TranslationRepository.TranslationCallback {
            override fun onTranslationComplete(translatedData: Map<String, String>) {
                callback.onComplete(translatedData)
            }

            override fun onTranslationFailed(error: String?) {
                callback.onFailed(error)
            }
        })
    }
}
