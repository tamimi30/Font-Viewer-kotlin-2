package com.oneui.fontviewer.ui.appscreen.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.widget.Toast

import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.ViewModelProvider
import androidx.preference.EditTextPreference
import androidx.preference.DropDownPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat

import dev.oneuiproject.oneui.preference.HorizontalRadioPreference
import dev.oneuiproject.oneui.preference.internal.PreferenceRelatedCard
import dev.oneuiproject.oneui.utils.PreferenceUtils

import com.oneui.fontviewer.R
import com.oneui.fontviewer.ui.core.base.ActivityTracker
import com.oneui.fontviewer.ui.appscreen.about.AboutActivity
import com.oneui.fontviewer.ui.appscreen.settings.update.UpdateCardController
import com.oneui.fontviewer.ui.core.anim.TransitionUtils

class SettingsFragment : PreferenceFragmentCompat() {

    private lateinit var mContext: Context
    private lateinit var viewModel: SettingsViewModel

    private var languagePreference: DropDownPreference? = null

    // لمزامنة أول قيمة تصل من DataStore مع لغة النظام الفعلية (مرة واحدة فقط)
    private var mLanguageSyncedAfterLoad = false
    private var themePreference: HorizontalRadioPreference? = null
    private var themeAutoPreference: SwitchPreferenceCompat? = null
    
    private var fontPreviewPreference: SwitchPreferenceCompat? = null
    private var translationPreference: SwitchPreferenceCompat? = null
    private var previewTextPreference: EditTextPreference? = null
    private var reportIssuePreference: Preference? = null

    private var mRelatedCard: PreferenceRelatedCard? = null

    override fun onAttach(context: Context) {
        super.onAttach(context)
        mContext = context
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.preferences, rootKey)

        // بطاقة التحديث (أعلى القائمة) تُحذف هنا إذا لم يتوفر تحديث، لنفس سبب بطاقة الروابط أدناه:
        // أي تغيير في عناصر القائمة يجب أن يحدث قبل ربطها بالمحوّل وليس بعده.
        UpdateCardController(this).attach()

        // بطاقة الروابط تُضاف هنا (قبل ربط القائمة بالمحوّل) وليس في onStart أو onResume. إضافتها بعد الربط
        // تجعل المحوّل يضيفها لاحقاً في رسالة مؤجلة، أي بعد أول رسم للقائمة، فتطول القائمة بعد أن استعاد
        // RecyclerView موضع التمرير مرة واحدة، فيضيع الموضع عندما تكون القائمة قصيرة (حجم خط صغير).
        setupRelatedCard()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel = ViewModelProvider(this).get(SettingsViewModel::class.java)

        initPreferences()
        setupPreferenceListeners()
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        syncLanguageFromSystem()
    }

    /**
     * يزامن DataStore وقائمة اللغة مع لغة التطبيق الفعلية في النظام (من أندرويد 13).
     *
     * لغة التطبيق قد تتغير من إعدادات النظام دون علم DataStore، فنقارن قيمة DataStore نفسها
     * (وليس قيمة الـ preference، لأنها تبدأ بالقيمة الافتراضية "0" وهي نفس System default،
     * فتبدو متطابقة مع النظام قبل أن تصل قيمة DataStore القديمة وتُعرض خطأً).
     */
    private fun syncLanguageFromSystem() {
        val langPref = languagePreference
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || langPref == null) {
            return
        }

        val dataStoreLang = viewModel.languageMode.value
        if (dataStoreLang == null) {
            // لم تصل القيمة من DataStore بعد، سيستدعي المراقب هذه الدالة عند وصولها
            return
        }

        val actualLang = viewModel.systemAssignedLanguage
        if (dataStoreLang != actualLang) {
            langPref.value = actualLang.toString()
            viewModel.syncLanguageModeFromSystem(actualLang)
        }
    }


    private fun initPreferences() {

        val langPref = findPreference<DropDownPreference>("language_mode")
        languagePreference = langPref
        if (langPref != null) {
            langPref.seslSetSummaryColor(getColoredSummaryColor(true))
            langPref.setOnPreferenceChangeListener { _, newValue ->
                val mode = (newValue as String).toInt()
                Handler(Looper.getMainLooper())
                        .postDelayed({
                            // التقاط صورة للشاشة باللغة الحالية قبل تغييرها (لأنيميشن التغيير)
                            TransitionUtils.prepareForLanguageChange(activity)
                            viewModel.setLanguageMode(mode)
                        }, 250)
                true
            }
        }

        val themePref = findPreference<HorizontalRadioPreference>("theme_mode")
        themePreference = themePref
        if (themePref != null) {
            themePref.setDividerEnabled(false)
            themePref.setTouchEffectEnabled(false)
        }

        themeAutoPreference = findPreference("theme_auto")

        

        val fontPreviewPref = findPreference<SwitchPreferenceCompat>("font_preview_enabled")
        fontPreviewPreference = fontPreviewPref
        if (fontPreviewPref != null) {
            fontPreviewPref.seslSetSummaryColor(getColoredSummaryColor(false))
            fontPreviewPref.setOnPreferenceChangeListener { _, newValue ->
                val enabled = newValue as Boolean
                viewModel.setFontPreviewEnabled(enabled)
                true
            }
        }

        val translationPref = findPreference<SwitchPreferenceCompat>("enable_translation")
        translationPreference = translationPref
        if (translationPref != null) {
            translationPref.seslSetSummaryColor(getColoredSummaryColor(false))
            translationPref.setOnPreferenceChangeListener { _, newValue ->
                val enabled = newValue as Boolean
                viewModel.setTranslationEnabled(enabled)
                true
            }
        }

        val previewTextPref = findPreference<EditTextPreference>("preview_text")
        previewTextPreference = previewTextPref
        if (previewTextPref != null) {
            previewTextPref.seslSetSummaryColor(getColoredSummaryColor(true))
            previewTextPref.setOnPreferenceChangeListener { _, newValue ->
                val text = newValue as String
                viewModel.setPreviewText(text)
                true
            }
        }

        val aboutPreference = findPreference<Preference>("about_app")
        if (aboutPreference != null) {
            aboutPreference.setOnPreferenceClickListener {
                val intent = Intent(mContext, AboutActivity::class.java)
                startActivity(intent)
                true
            }
        }

        val reportPref = findPreference<Preference>("report_issue")
        reportIssuePreference = reportPref
        if (reportPref != null) {
            reportPref.setOnPreferenceClickListener {
                val emailIntent = Intent(Intent.ACTION_SENDTO)
                emailIntent.data = Uri.parse(
                        "mailto:" + mContext.getString(R.string.feedback_email))
                emailIntent.putExtra(
                        Intent.EXTRA_SUBJECT,
                        mContext.getString(R.string.settings_report_issue_email_subject))
                try {
                    startActivity(Intent.createChooser(emailIntent, null))
                } catch (e: ActivityNotFoundException) {
                }
                true
            }
        }
    }

    private fun setupPreferenceListeners() {
        val themePref = themePreference
        if (themePref != null) {
            themePref.setOnPreferenceChangeListener { _, newValue ->
                val value = newValue as String
                val mode = value.toInt()

                // التقاط صورة للثيم الحالي قبل تغييره (لأنيميشن تغيير الثيم)
                TransitionUtils.prepareForThemeChange(requireActivity())

                if (viewModel.isDarkThemeMode(mode)) {
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                } else {
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                }

                viewModel.setThemeMode(mode)

                true
            }
        }

        val themeAutoPref = themeAutoPreference
        if (themeAutoPref != null) {
            themeAutoPref.setOnPreferenceChangeListener { _, newValue ->
                val enabled = newValue as Boolean

                themePreference?.isEnabled = !enabled

                // تأخير تطبيق الثيم حتى ينهي الـ switch حركته.
                // ملاحظة: viewModel.setThemeAuto() يستدعي applyTheme() بنفسه، لذلك يجب أن يكون
                // داخل التأخير أيضاً وإلا سيُطبَّق الثيم فوراً.
                Handler(Looper.getMainLooper()).postDelayed({
                    // التقاط صورة للثيم الحالي قبل تغييره (لأنيميشن تغيير الثيم)
                    TransitionUtils.prepareForThemeChange(activity)

                    if (enabled) {
                        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
                    } else {
                        val savedMode = viewModel.savedThemeMode
                        if (viewModel.isDarkThemeMode(savedMode)) {
                            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                        } else {
                            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                        }
                    }

                    viewModel.setThemeAuto(enabled)
                }, THEME_AUTO_SWITCH_DELAY_MS)

                true
            }
        }
    }

    private fun observeViewModel() {
        viewModel.languageMode.observe(this) { mode ->
            val langPref = languagePreference
            if (langPref != null && mode != null) {
                langPref.value = mode.toString()

                // أول قيمة تصل قد تكون قديمة (اللغة تغيّرت من إعدادات النظام)، نصححها مرة واحدة.
                // لا نكررها بعد ذلك حتى لا نتعارض مع تغيير اللغة من هذه الشاشة.
                if (!mLanguageSyncedAfterLoad) {
                    mLanguageSyncedAfterLoad = true
                    syncLanguageFromSystem()
                }
            }
        }

        viewModel.themeMode.observe(this) { mode ->
            val themePref = themePreference
            if (themePref != null && mode != null) {
                themePref.setValue(mode.toString())
            }
        }

        viewModel.themeAuto.observe(this) { enabled ->
            val themeAutoPref = themeAutoPreference
            if (themeAutoPref != null && enabled != null) {
                themeAutoPref.isChecked = enabled

                themePreference?.isEnabled = !enabled
            }
        }

        

        viewModel.fontPreviewEnabled.observe(this) { enabled ->
            val fontPreviewPref = fontPreviewPreference
            if (fontPreviewPref != null && enabled != null) {
                fontPreviewPref.isChecked = enabled
            }
        }

        viewModel.translationEnabled.observe(this) { enabled ->
            val translationPref = translationPreference
            if (translationPref != null && enabled != null) {
                translationPref.isChecked = enabled
            }
        }

        viewModel.previewText.observe(this) { text ->
            val previewTextPref = previewTextPreference
            if (previewTextPref != null && text != null) {
                previewTextPref.text = text
            }
        }

        viewModel.settingsEvent.observe(this) { event ->
            if (event != null && event.getContentIfNotHandled()) {
                handleSettingsEvent(event)
            }
        }
    }

    private fun handleSettingsEvent(event: SettingsViewModel.SettingsEvent) {
        when (event.type) {
            SettingsViewModel.SettingsEventType.SHOW_TOAST -> {
                if (event.messageResId != 0) {
                    Toast.makeText(mContext, event.messageResId, Toast.LENGTH_SHORT).show()
                } else if (event.message != null) {
                    Toast.makeText(mContext, event.message, Toast.LENGTH_SHORT).show()
                }
            }

            SettingsViewModel.SettingsEventType.RECREATE_ACTIVITY -> {
                if (activity != null) {
                    requireActivity().recreate()
                }
            }

            SettingsViewModel.SettingsEventType.RECREATE_ALL_ACTIVITIES -> {
                ActivityTracker.recreateAllActivities()
            }

        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.setBackgroundColor(mContext.getColor(dev.oneuiproject.oneui.design.R.color.oui_background_color))
        listView.seslSetLastRoundedCorner(false)
    }

    private fun setupRelatedCard() {
        if (mRelatedCard == null) {
            val relatedCard = PreferenceUtils.createRelatedCard(requireContext())
            mRelatedCard = relatedCard

            updateRelatedCardText(mContext)

            relatedCard.show(this)
        }
    }

    private fun updateRelatedCardText(context: Context) {
        val relatedCard = mRelatedCard
        if (relatedCard != null) {
            relatedCard.setTitleText(context.getString(R.string.oui_relative_description))

            relatedCard.removeCardButtons()

            relatedCard.addButton(context.getString(R.string.share_app)) {
                        val shareIntent = Intent(Intent.ACTION_SEND)
                        shareIntent.type = "text/plain"
                        shareIntent.putExtra(
                                Intent.EXTRA_TEXT,
                                "https://play.google.com/store/apps/details?id="
                                        + context.packageName
                        )
                        startActivity(Intent.createChooser(shareIntent, null))
                    }
                    .addButton(context.getString(R.string.rate_app)) {
                        try {
                            startActivity(Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("market://details?id=" + context.packageName)
                            ))
                        } catch (e: ActivityNotFoundException) {
                            startActivity(Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://play.google.com/store/apps/details?id="
                                            + context.packageName)
                            ))
                        }
                    }
        }
    }

    private fun getColoredSummaryColor(enabled: Boolean): ColorStateList {
        if (enabled) {
            val colorPrimaryDark = TypedValue()
            mContext.theme.resolveAttribute(
                    dev.oneuiproject.oneui.design.R.attr.colorPrimaryDark, colorPrimaryDark, true)

            val states = arrayOf(
                    intArrayOf(android.R.attr.state_enabled),
                    intArrayOf(-android.R.attr.state_enabled)
            )
            val colors = intArrayOf(
                    Color.argb(0xff,
                            Color.red(colorPrimaryDark.data),
                            Color.green(colorPrimaryDark.data),
                            Color.blue(colorPrimaryDark.data)),
                    Color.argb(0x4d,
                            Color.red(colorPrimaryDark.data),
                            Color.green(colorPrimaryDark.data),
                            Color.blue(colorPrimaryDark.data))
            )
            return ColorStateList(states, colors)
        } else {
            val outValue = TypedValue()
            mContext.theme.resolveAttribute(
                    dev.oneuiproject.oneui.design.R.attr.isLightTheme, outValue, true)
            return mContext.getColorStateList(if (outValue.data != 0)
                    dev.oneuiproject.oneui.design.R.color.sesl_secondary_text_light
                    else dev.oneuiproject.oneui.design.R.color.sesl_secondary_text_dark)
        }
    }

    companion object {
        // مدة التأخير (بالمللي ثانية) قبل تطبيق الثيم عند الضغط على switch "ثيم النظام"،
        // حتى ينهي الـ switch حركته أولاً. غيّر القيمة لزيادة أو تقليل التأخير.
        private const val THEME_AUTO_SWITCH_DELAY_MS = 250L
    }
}
