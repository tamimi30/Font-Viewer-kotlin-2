package com.oneui.fontviewer.data

import android.content.Context
import android.util.Log

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesFactory
import androidx.datastore.preferences.core.PreferencesKeys
import androidx.datastore.preferences.rxjava3.RxPreferenceDataStoreBuilder
import androidx.datastore.rxjava3.RxDataStore

import io.reactivex.rxjava3.core.Flowable
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.functions.Function
import io.reactivex.rxjava3.processors.BehaviorProcessor
import io.reactivex.rxjava3.processors.FlowableProcessor

/**
 * AppDataStore - the single app-wide DataStore.
 * Holds the user settings and the persisted state of each feature
 * (local/system/favorite lists, sorting, font viewer).
 * All SharedPreferences removed and replaced with DataStore.
 * Note: the persisted file name stays "settings" (DATASTORE_NAME) so existing user data is kept.
 */
class AppDataStore private constructor(context: Context) {

    private val dataStore: RxDataStore<Preferences> = RxPreferenceDataStoreBuilder(
        context.applicationContext,
        DATASTORE_NAME
    ).build()

    // ★ نسخة محفوظة في الذاكرة من آخر إعدادات قُرئت من القرص ★
    // السبب: أجزاء كثيرة من التطبيق تستدعي blockingFirst() على الخيط الرئيسي أثناء الإقلاع
    // (Application وSortManager ومدراء التفضيلات والمحوّلات وattachBaseContext ...)، وكل استدعاء منها
    // كان يمر عبر طابور DataStore وخيوط الـ IO ويُبقي الخيط الرئيسي ينتظر. بعد إعادة تشغيل الجهاز يكون
    // القرص والمعالج مشغولين بإقلاع النظام، فتتراكم هذه الانتظارات المتتالية حتى تتجاوز 5 ثوانٍ ويظهر
    // "التطبيق لا يستجيب" (ANR). الآن يُقرأ الملف مرة واحدة فقط في الخلفية عند إنشاء الكائن،
    // وتعود كل القراءات التالية فورياً من الذاكرة، مع بقاء كل Flowable يتلقى التحديثات كما كان.
    private val snapshotSource: BehaviorProcessor<Preferences> = BehaviorProcessor.create()
    private val snapshot: FlowableProcessor<Preferences> = snapshotSource.toSerialized()

    // Core keys
    // Initialize core keys
    private val KEY_LANGUAGE_MODE: Preferences.Key<Int> = PreferencesKeys.intKey("language_mode")
    private val KEY_THEME_MODE: Preferences.Key<Int> = PreferencesKeys.intKey("theme_mode")
    private val KEY_THEME_AUTO: Preferences.Key<Boolean> = PreferencesKeys.booleanKey("theme_auto")
    private val KEY_FONT_PREVIEW_ENABLED: Preferences.Key<Boolean> = PreferencesKeys.booleanKey("font_preview_enabled")
    private val KEY_TRANSLATION_ENABLED: Preferences.Key<Boolean> = PreferencesKeys.booleanKey("translation_enabled")
    private val KEY_PREVIEW_TEXT: Preferences.Key<String> = PreferencesKeys.stringKey("preview_text")
    private val KEY_LAST_OPENED_FONT_PATH: Preferences.Key<String> = PreferencesKeys.stringKey("last_opened_font_path")
    private val KEY_FOLDER_PATH: Preferences.Key<String> = PreferencesKeys.stringKey("folder_path")

    // Local fonts keys (Local fonts)
    // Initialize FontList (Local) keys
    private val KEY_SORT_TYPE: Preferences.Key<String> = PreferencesKeys.stringKey("sort_type")
    private val KEY_SORT_ASCENDING: Preferences.Key<Boolean> = PreferencesKeys.booleanKey("sort_ascending")
    private val KEY_LAST_OPENED_SYSTEM_FONT_PATH: Preferences.Key<String> = PreferencesKeys.stringKey("last_opened_system_font_path")

    // ★ System fonts sort keys — منفصلة تماماً عن مفاتيح المجلد المحلي ★
    // ★ Initialize System Font sort keys ★
    private val KEY_SYSTEM_SORT_TYPE: Preferences.Key<String> = PreferencesKeys.stringKey("system_sort_type")
    private val KEY_SYSTEM_SORT_ASCENDING: Preferences.Key<Boolean> = PreferencesKeys.booleanKey("system_sort_ascending")

    // ★ Favorites sort keys — منفصلة تماماً لتجنب أي تعارض مع القوائم الأخرى ★
    // ★ Initialize Favorites sort keys ★
    private val KEY_FAVORITES_SORT_TYPE: Preferences.Key<String> = PreferencesKeys.stringKey("favorites_sort_type")
    private val KEY_FAVORITES_SORT_ASCENDING: Preferences.Key<Boolean> = PreferencesKeys.booleanKey("favorites_sort_ascending")

    // ★ Favorites last opened font key — منفصل تماماً عن مفتاح الخطوط المحلية ★
    // ★ Initialize Favorites last opened font key ★
    private val KEY_LAST_OPENED_FAVORITE_FONT_PATH: Preferences.Key<String> = PreferencesKeys.stringKey("last_opened_favorite_font_path")

    // Font viewer keys
    // Initialize Font Viewer keys
    private val KEY_VIEWER_FONT_PATH: Preferences.Key<String> = PreferencesKeys.stringKey("viewer_font_path")
    private val KEY_VIEWER_FILE_NAME: Preferences.Key<String> = PreferencesKeys.stringKey("viewer_file_name")
    private val KEY_VIEWER_REAL_NAME: Preferences.Key<String> = PreferencesKeys.stringKey("viewer_real_name")
    private val KEY_VIEWER_FONT_WEIGHT: Preferences.Key<Float> = PreferencesKeys.floatKey("viewer_font_weight")

    // ★ مفاتيح محاور الخط المتغير الإضافية: العرض، التدرج، الاستدارة، الميل، والتباعد الأحادي ★
    // ★ Initialize additional variable-axis keys ★
    private val KEY_VIEWER_FONT_WIDTH: Preferences.Key<Float> = PreferencesKeys.floatKey("viewer_font_width")
    private val KEY_VIEWER_FONT_GRADE: Preferences.Key<Float> = PreferencesKeys.floatKey("viewer_font_grade")
    private val KEY_VIEWER_FONT_ROUNDNESS: Preferences.Key<Float> = PreferencesKeys.floatKey("viewer_font_roundness")
    private val KEY_VIEWER_FONT_ITALIC_AXIS: Preferences.Key<Float> = PreferencesKeys.floatKey("viewer_font_italic_axis")
    private val KEY_VIEWER_FONT_MONOSPACE: Preferences.Key<Float> = PreferencesKeys.floatKey("viewer_font_monospace")

    init {
        startSnapshotSync()
    }

    /**
     * يبدأ اشتراكاً واحداً دائماً على DataStore يُغذّي النسخة المحفوظة في الذاكرة.
     * القراءة الفعلية من القرص تحدث على خيط DataStore الخاص به، فلا تحجب الخيط الذي أنشأ الكائن.
     */
    private fun startSnapshotSync() {
        dataStore.data().subscribe(
            { prefs -> publishSnapshot(prefs) },
            { error ->
                // تعذّرت قراءة الملف (تلف مثلاً): نمرر إعدادات فارغة ليأخذ كل قارئ قيمه الافتراضية
                // بدل أن ينتظر للأبد، وهذا نفس ما كان يحدث سابقاً حين يلتقط المستدعي الاستثناء
                Log.e(TAG, "Failed to read settings, falling back to defaults", error)
                if (!snapshotSource.hasValue()) {
                    snapshot.onNext(PreferencesFactory.createEmpty())
                }
            }
        )
    }

    /**
     * ينشر الإعدادات الجديدة للنسخة المحفوظة، ويتجاهل القيمة المطابقة تماماً للحالية
     * (كما كان DataStore يفعل) حتى لا يتلقى المراقبون تحديثاً مكرراً لا تغيير فيه.
     */
    private fun publishSnapshot(prefs: Preferences) {
        val current = snapshotSource.value
        if (current == null || current != prefs) {
            snapshot.onNext(prefs)
        }
    }

    /**
     * مصدر البيانات الذي تقرأ منه كل دوال get...: النسخة المحفوظة في الذاكرة بدل بدء قراءة جديدة من DataStore.
     * أول قارئ ينتظر فقط إلى أن تصل القراءة الأولى من القرص، وكل من بعده يحصل على القيمة فوراً.
     */
    private fun data(): Flowable<Preferences> {
        return snapshot.onBackpressureLatest()
    }

    /**
     * كل الكتابات تمر من هنا: بعد نجاح الحفظ نحدّث النسخة المحفوظة فوراً قبل أن يستلم المستدعي نتيجة النجاح،
     * فإذا قرأ المستدعي القيمة مباشرة بعد الحفظ (مثل applyTheme بعد setThemeMode) وجد القيمة الجديدة لا القديمة.
     */
    private fun update(transform: Function<Preferences, Single<Preferences>>): Single<Preferences> {
        return dataStore.updateDataAsync(transform).doOnSuccess { publishSnapshot(it) }
    }

    // ════════════════════════════════════════════════════════════
    // Language Mode
    // ════════════════════════════════════════════════════════════

    fun getLanguageMode(): Flowable<Int> {
        return data().map { prefs ->
            prefs[KEY_LANGUAGE_MODE] ?: DEFAULT_LANGUAGE_MODE
        }
    }

    fun setLanguageMode(mode: Int): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_LANGUAGE_MODE] = mode
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Theme Mode
    // ════════════════════════════════════════════════════════════

    fun getThemeMode(): Flowable<Int> {
        return data().map { prefs ->
            prefs[KEY_THEME_MODE] ?: DEFAULT_THEME_MODE
        }
    }

    fun setThemeMode(mode: Int): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_THEME_MODE] = mode
            Single.just(mutablePrefs)
        }
    }

    fun getThemeAuto(): Flowable<Boolean> {
        return data().map { prefs ->
            prefs[KEY_THEME_AUTO] ?: DEFAULT_THEME_AUTO
        }
    }

    fun setThemeAuto(auto: Boolean): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_THEME_AUTO] = auto
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Font Preview
    // ════════════════════════════════════════════════════════════

    fun getFontPreviewEnabled(): Flowable<Boolean> {
        return data().map { prefs ->
            prefs[KEY_FONT_PREVIEW_ENABLED] ?: DEFAULT_FONT_PREVIEW_ENABLED
        }
    }

    fun setFontPreviewEnabled(enabled: Boolean): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_FONT_PREVIEW_ENABLED] = enabled
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Translation
    // ════════════════════════════════════════════════════════════

    fun getTranslationEnabled(): Flowable<Boolean> {
        return data().map { prefs ->
            prefs[KEY_TRANSLATION_ENABLED] ?: DEFAULT_TRANSLATION_ENABLED
        }
    }

    fun setTranslationEnabled(enabled: Boolean): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_TRANSLATION_ENABLED] = enabled
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Preview Text
    // ════════════════════════════════════════════════════════════

    fun getPreviewText(): Flowable<String> {
        return data().map { prefs ->
            prefs[KEY_PREVIEW_TEXT] ?: DEFAULT_PREVIEW_TEXT
        }
    }

    fun setPreviewText(text: String): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_PREVIEW_TEXT] = text
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Last Opened Font (Local)
    // ════════════════════════════════════════════════════════════

    // ملاحظة: RxJava3 لا يقبل null داخل map، لذلك عند غياب القيمة ينتهي الـ Flowable بخطأ (NullPointerException)
    // ويلتقطه المستدعي (try/catch حول blockingFirst) كما كان يحدث في النسخة الأصلية. نفس الملاحظة تنطبق على
    // كل دوال القراءة الأخرى التي تعيد مساراً أو اسماً قد يكون غير موجود.
    fun getLastOpenedFontPath(): Flowable<String> {
        return data().map { prefs ->
            prefs[KEY_LAST_OPENED_FONT_PATH]!!
        }
    }

    fun setLastOpenedFontPath(path: String?): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            if (path != null) {
                mutablePrefs[KEY_LAST_OPENED_FONT_PATH] = path
            } else {
                mutablePrefs.remove(KEY_LAST_OPENED_FONT_PATH)
            }
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Last Opened Font (Favorites)
    // ════════════════════════════════════════════════════════════

    fun getLastOpenedFavoriteFontPath(): Flowable<String> {
        return data().map { prefs ->
            prefs[KEY_LAST_OPENED_FAVORITE_FONT_PATH]!!
        }
    }

    fun setLastOpenedFavoriteFontPath(path: String?): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            if (path != null) {
                mutablePrefs[KEY_LAST_OPENED_FAVORITE_FONT_PATH] = path
            } else {
                mutablePrefs.remove(KEY_LAST_OPENED_FAVORITE_FONT_PATH)
            }
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Folder Path
    // ════════════════════════════════════════════════════════════

    fun getFolderPath(): Flowable<String> {
        return data().map { prefs ->
            prefs[KEY_FOLDER_PATH]!!
        }
    }

    fun setFolderPath(path: String?): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            if (path != null) {
                mutablePrefs[KEY_FOLDER_PATH] = path
            } else {
                mutablePrefs.remove(KEY_FOLDER_PATH)
            }
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Sort Options (Local Folder Fonts)
    // ════════════════════════════════════════════════════════════

    fun getSortType(): Flowable<String> {
        return data().map { prefs ->
            prefs[KEY_SORT_TYPE] ?: "NAME"
        }
    }

    fun setSortType(type: String): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_SORT_TYPE] = type
            Single.just(mutablePrefs)
        }
    }

    fun getSortAscending(): Flowable<Boolean> {
        return data().map { prefs ->
            prefs[KEY_SORT_ASCENDING] ?: true
        }
    }

    fun setSortAscending(ascending: Boolean): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_SORT_ASCENDING] = ascending
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Sort Options (System Fonts) ★ منفصلة تماماً لتجنب التجمد ★
    // ════════════════════════════════════════════════════════════

    fun getSystemSortType(): Flowable<String> {
        return data().map { prefs ->
            prefs[KEY_SYSTEM_SORT_TYPE] ?: "NAME"
        }
    }

    fun setSystemSortType(type: String): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_SYSTEM_SORT_TYPE] = type
            Single.just(mutablePrefs)
        }
    }

    fun getSystemSortAscending(): Flowable<Boolean> {
        return data().map { prefs ->
            prefs[KEY_SYSTEM_SORT_ASCENDING] ?: true
        }
    }

    fun setSystemSortAscending(ascending: Boolean): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_SYSTEM_SORT_ASCENDING] = ascending
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Sort Options (Favorites) ★ منفصلة تماماً لتجنب أي تعارض ★
    // ════════════════════════════════════════════════════════════

    fun getFavoritesSortType(): Flowable<String> {
        return data().map { prefs ->
            prefs[KEY_FAVORITES_SORT_TYPE] ?: "NAME"
        }
    }

    fun setFavoritesSortType(type: String): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_FAVORITES_SORT_TYPE] = type
            Single.just(mutablePrefs)
        }
    }

    fun getFavoritesSortAscending(): Flowable<Boolean> {
        return data().map { prefs ->
            prefs[KEY_FAVORITES_SORT_ASCENDING] ?: true
        }
    }

    fun setFavoritesSortAscending(ascending: Boolean): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_FAVORITES_SORT_ASCENDING] = ascending
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Last Opened System Font
    // ════════════════════════════════════════════════════════════

    fun getLastOpenedSystemFontPath(): Flowable<String> {
        return data().map { prefs ->
            prefs[KEY_LAST_OPENED_SYSTEM_FONT_PATH]!!
        }
    }

    fun setLastOpenedSystemFontPath(path: String?): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            if (path != null) {
                mutablePrefs[KEY_LAST_OPENED_SYSTEM_FONT_PATH] = path
            } else {
                mutablePrefs.remove(KEY_LAST_OPENED_SYSTEM_FONT_PATH)
            }
            Single.just(mutablePrefs)
        }
    }

    // ════════════════════════════════════════════════════════════
    // Font Viewer - Last Viewed Font
    // ════════════════════════════════════════════════════════════

    fun setLastViewedFont(path: String?, fileName: String?, realName: String?): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            if (path != null) mutablePrefs[KEY_VIEWER_FONT_PATH] = path
            if (fileName != null) mutablePrefs[KEY_VIEWER_FILE_NAME] = fileName
            if (realName != null) {
                mutablePrefs[KEY_VIEWER_REAL_NAME] = realName
            } else {
                mutablePrefs.remove(KEY_VIEWER_REAL_NAME)
            }
            Single.just(mutablePrefs)
        }
    }

    fun clearLastViewedFont(): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs.remove(KEY_VIEWER_FONT_PATH)
            mutablePrefs.remove(KEY_VIEWER_FILE_NAME)
            mutablePrefs.remove(KEY_VIEWER_REAL_NAME)
            Single.just(mutablePrefs)
        }
    }

    fun getViewerFontPath(): Flowable<String> {
        return data().map { prefs -> prefs[KEY_VIEWER_FONT_PATH]!! }
    }

    fun getViewerFileName(): Flowable<String> {
        return data().map { prefs -> prefs[KEY_VIEWER_FILE_NAME]!! }
    }

    fun getViewerRealName(): Flowable<String> {
        return data().map { prefs -> prefs[KEY_VIEWER_REAL_NAME]!! }
    }


    // ════════════════════════════════════════════════════════════
    // Font Viewer - Font Weight
    // ════════════════════════════════════════════════════════════

    fun setViewerFontWeight(weight: Float): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_VIEWER_FONT_WEIGHT] = weight
            Single.just(mutablePrefs)
        }
    }

    fun getViewerFontWeight(): Flowable<Float> {
        return data().map { prefs ->
            prefs[KEY_VIEWER_FONT_WEIGHT] ?: DEFAULT_VIEWER_FONT_WEIGHT
        }
    }

    // ════════════════════════════════════════════════════════════
    // Font Viewer - Width Axis (wdth)
    // ════════════════════════════════════════════════════════════

    fun setViewerFontWidth(width: Float): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_VIEWER_FONT_WIDTH] = width
            Single.just(mutablePrefs)
        }
    }

    fun getViewerFontWidth(): Flowable<Float> {
        return data().map { prefs ->
            prefs[KEY_VIEWER_FONT_WIDTH] ?: DEFAULT_VIEWER_FONT_WIDTH
        }
    }

    // ════════════════════════════════════════════════════════════
    // Font Viewer - Grade Axis (GRAD)
    // ════════════════════════════════════════════════════════════

    fun setViewerFontGrade(grade: Float): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_VIEWER_FONT_GRADE] = grade
            Single.just(mutablePrefs)
        }
    }

    fun getViewerFontGrade(): Flowable<Float> {
        return data().map { prefs ->
            prefs[KEY_VIEWER_FONT_GRADE] ?: DEFAULT_VIEWER_FONT_GRADE
        }
    }

    // ════════════════════════════════════════════════════════════
    // Font Viewer - Roundness Axis (ROND)
    // ════════════════════════════════════════════════════════════

    fun setViewerFontRoundness(roundness: Float): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_VIEWER_FONT_ROUNDNESS] = roundness
            Single.just(mutablePrefs)
        }
    }

    fun getViewerFontRoundness(): Flowable<Float> {
        return data().map { prefs ->
            prefs[KEY_VIEWER_FONT_ROUNDNESS] ?: DEFAULT_VIEWER_FONT_ROUNDNESS
        }
    }

    // ════════════════════════════════════════════════════════════
    // Font Viewer - Italic Axis (ital)
    // ════════════════════════════════════════════════════════════

    fun setViewerFontItalicAxis(italValue: Float): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_VIEWER_FONT_ITALIC_AXIS] = italValue
            Single.just(mutablePrefs)
        }
    }

    fun getViewerFontItalicAxis(): Flowable<Float> {
        return data().map { prefs ->
            prefs[KEY_VIEWER_FONT_ITALIC_AXIS] ?: DEFAULT_VIEWER_FONT_ITALIC_AXIS
        }
    }

    // ════════════════════════════════════════════════════════════
    // Font Viewer - Monospace Axis (MONO)
    // ════════════════════════════════════════════════════════════

    fun setViewerFontMonospace(monospaceValue: Float): Single<Preferences> {
        return update { prefs ->
            val mutablePrefs: MutablePreferences = prefs.toMutablePreferences()
            mutablePrefs[KEY_VIEWER_FONT_MONOSPACE] = monospaceValue
            Single.just(mutablePrefs)
        }
    }

    fun getViewerFontMonospace(): Flowable<Float> {
        return data().map { prefs ->
            prefs[KEY_VIEWER_FONT_MONOSPACE] ?: DEFAULT_VIEWER_FONT_MONOSPACE
        }
    }

    companion object {

        private const val TAG = "AppDataStore"
        private const val DATASTORE_NAME = "settings"

        @Volatile
        private var INSTANCE: AppDataStore? = null

        // Default values
        const val DEFAULT_LANGUAGE_MODE = 0
        const val DEFAULT_THEME_MODE = 0
        const val DEFAULT_THEME_AUTO = true
        const val DEFAULT_FONT_PREVIEW_ENABLED = true
        const val DEFAULT_TRANSLATION_ENABLED = false
        const val DEFAULT_PREVIEW_TEXT: String =
            "The quick brown fox jumps over the lazy dog.\n\n" +
            "0123456789"
        const val DEFAULT_VIEWER_FONT_WEIGHT = 400f

        // ★ القيم الافتراضية لمحاور الخط المتغير الإضافية ★
        const val DEFAULT_VIEWER_FONT_WIDTH       = 100f
        const val DEFAULT_VIEWER_FONT_GRADE       = 0f
        const val DEFAULT_VIEWER_FONT_ROUNDNESS   = 0f
        const val DEFAULT_VIEWER_FONT_ITALIC_AXIS = 0f
        const val DEFAULT_VIEWER_FONT_MONOSPACE   = 0f

        @JvmStatic
        fun getInstance(context: Context): AppDataStore {
            return INSTANCE ?: synchronized(AppDataStore::class.java) {
                INSTANCE ?: AppDataStore(context).also { INSTANCE = it }
            }
        }
    }
}
