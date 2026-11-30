package com.oneui.fontviewer.ui.appscreen.settings

import android.content.res.Configuration
import android.os.Bundle
import android.view.MenuItem

import androidx.lifecycle.ViewModelProvider

import com.oneui.fontviewer.R
import com.oneui.fontviewer.ui.core.base.BaseActivity
import com.oneui.fontviewer.ui.core.utils.LocaleHelper
import com.oneui.fontviewer.ui.core.viewmodel.UpdateViewModel
import com.oneui.fontviewer.ui.core.anim.TransitionUtils

import dev.oneuiproject.oneui.layout.ToolbarLayout

class SettingsActivity : BaseActivity() {

    private var mToolbarLayout: ToolbarLayout? = null

    // اللغة التي تعرضها هذه الشاشة حالياً
    // نخزّن الوسم الكامل (مثل ar أو ar-MA) وليس رمز اللغة فقط، لأن مقارنة رمز اللغة وحده تعتبر
    // ar و ar-MA لغة واحدة فلا تُعاد بناء الشاشة عند التبديل بينهما
    private var mDisplayedLanguage: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // فتح الإعدادات من جديد يبدأ جلسة جديدة: تعود بطاقة التحديث إذا كان المستخدم أخفاها بـ "ليس الآن".
        // إعادة البناء بسبب تغيير اللغة أو الثيم (savedInstanceState != null) لا تنهي الجلسة.
        // يجب أن يتم هذا قبل إنشاء SettingsFragment.
        if (savedInstanceState == null) {
            ViewModelProvider(this).get(UpdateViewModel::class.java).beginSettingsSession()
        }

        mDisplayedLanguage = resources.configuration.locales[0].toLanguageTag()
        setContentView(R.layout.activity_settings)

        initToolbar()

        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.settings_container, SettingsFragment())
                .commit()
        }
    }

    private fun initToolbar() {
        mToolbarLayout = findViewById(R.id.toolbar_layout)
        mToolbarLayout?.let { toolbar ->
            toolbar.setNavigationButtonTooltip(getString(R.string.sesl_action_bar_up_description))
            toolbar.setNavigationButtonOnClickListener { finish() }
        }
    }


    /**
     * locale|layoutDirection في configChanges (المانيفيست) يمنع النظام من إعادة بناء هذه الشاشة
     * بنفسه (وهو ما كان يسبب الشاشة السوداء)، فنعيد بناءها نحن عند تغيّر اللغة.
     * اتجاه الواجهة بعد إعادة البناء يضمنه android:layoutDirection="locale" في activity_settings.xml.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        if (LocaleHelper.getCurrentLocaleTag(this) != mDisplayedLanguage) {
            // بين وصول التغيير وإعادة بناء الشاشة (~150ms) تتفاعل عناصر الشاشة الحيّة القديمة معه
            // (عناوين الأقسام تقفز، الـ App bar ينطوي ويتوسع...)، فنغطيها بصورة اللقطة حتى تبدأ
            // الشاشة الجديدة.
            TransitionUtils.freezeScreen(this)
            recreate()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        super.onBackPressed()
    }
}
