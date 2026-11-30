package com.oneui.fontviewer.ui.appscreen.about

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView

import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider

import dev.oneuiproject.oneui.layout.AppInfoLayout
import dev.oneuiproject.oneui.widget.Toast

import com.oneui.fontviewer.R
import com.oneui.fontviewer.data.update.model.UpdateCheckState
import com.oneui.fontviewer.ui.appscreen.license.LicensesActivity
import com.oneui.fontviewer.ui.core.update.UpdateLauncher
import com.oneui.fontviewer.ui.core.viewmodel.UpdateViewModel
import com.oneui.fontviewer.utils.update.AppLinks

class AboutActivity : AppCompatActivity() {

    private lateinit var appInfoLayout: AppInfoLayout
    private lateinit var updateViewModel: UpdateViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)

        appInfoLayout = findViewById(R.id.appInfoLayout)

        setButtonsWidth(
            0.61f,
            R.id.button_github,
            R.id.button_licenses,
            R.id.app_info_update
        )

        // لإضافة نص إضافي تحت رقم الإصدار استخدم:
        // appInfoLayout.addOptionalText("النص هنا")
        // (حُذف النصان التجريبيان Extra 1 و Extra 2 فقط، والمكتبة ما زالت تدعم النصوص الإضافية)

        updateViewModel = ViewModelProvider(this).get(UpdateViewModel::class.java)

        appInfoLayout.setMainButtonClickListener(object : AppInfoLayout.OnClickListener {
            override fun onUpdateClicked(v: View) {
                // نفس تطبيقات سامسونج: ننتقل إلى المتجر ونغلق صفحة "حول التطبيق"
                val opened = UpdateLauncher.open(
                    this@AboutActivity, updateViewModel.installSource,
                    updateViewModel.availableUpdateNow
                )
                if (opened) {
                    finish()
                } else {
                    Toast.makeText(
                        this@AboutActivity,
                        R.string.update_open_store_failed, Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onRetryClicked(v: View) {
                updateViewModel.retryCheck()
            }
        })

        // يعرض مؤشر التحميل ثم النتيجة. كل فتح جديد للصفحة يتحقق من التحديث من جديد.
        // إعادة بناء الصفحة نفسها (تدوير الشاشة مثلاً، savedInstanceState != null) لا تعيد التحقق،
        // وتعرض الحالة الحالية، إلا إذا كانت الحالة IDLE (مثلاً بعد إعادة إنشاء العملية).
        updateViewModel.checkState.observe(this) { state -> showCheckState(state) }
        if (savedInstanceState == null
            || updateViewModel.checkState.value == UpdateCheckState.IDLE
        ) {
            updateViewModel.requestAboutPageCheck()
        }
    }

    private fun showCheckState(state: UpdateCheckState) {
        when (state) {
            UpdateCheckState.UPDATE_AVAILABLE ->
                appInfoLayout.setStatus(AppInfoLayout.UPDATE_AVAILABLE)

            UpdateCheckState.UP_TO_DATE ->
                appInfoLayout.setStatus(AppInfoLayout.NO_UPDATE)

            UpdateCheckState.NO_CONNECTION ->
                appInfoLayout.setStatus(AppInfoLayout.NO_CONNECTION)

            UpdateCheckState.CHECK_FAILED -> {
                // زر "إعادة المحاولة" في المكتبة مرتبط بالحالة NO_CONNECTION نفسها، فنستخدمها،
                // ثم نستبدل نصها (يقول إن شبكة الهاتف غير مستقرة) بنص يناسب فشل غير الاتصال.
                // setStatus يضع النص فوراً، فيمكن تبديله مباشرة بعده
                appInfoLayout.setStatus(AppInfoLayout.NO_CONNECTION)
                val statusText: TextView? = appInfoLayout.findViewById(
                    dev.oneuiproject.oneui.design.R.id.app_info_update_notice
                )
                statusText?.setText(R.string.update_check_failed)
            }

            else ->
                appInfoLayout.setStatus(AppInfoLayout.LOADING)
        }
    }

    private fun setButtonsWidth(ratio: Float, vararg buttonIds: Int) {
        val res = resources
        val w = res.displayMetrics.widthPixels / res.configuration.orientation
        val width = (w * ratio).toInt()

        for (id in buttonIds) {
            val button: View? = findViewById(id)
            if (button != null) {
                val lp = button.layoutParams
                lp.width = width
                button.layoutParams = lp
            }
        }
    }

    fun openGithubPage(v: View) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(AppLinks.GITHUB_PROFILE_URL))
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No app can open the GitHub page: " + e.message)
        }
    }

    fun openLicensesPage(v: View) {
        val intent = Intent(this, LicensesActivity::class.java)
        startActivity(intent)
    }

    companion object {
        private const val TAG = "AboutActivity"
    }
}
