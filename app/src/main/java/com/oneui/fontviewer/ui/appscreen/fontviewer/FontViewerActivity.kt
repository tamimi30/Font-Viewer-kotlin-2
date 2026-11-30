package com.oneui.fontviewer.ui.appscreen.fontviewer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast

import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.ViewModelProvider

import com.google.android.material.floatingactionbutton.FloatingActionButton

import dev.oneuiproject.oneui.dialog.ProgressDialog
import dev.oneuiproject.oneui.layout.ToolbarLayout

import com.oneui.fontviewer.R
import com.oneui.fontviewer.ui.core.base.BaseActivity
import com.oneui.fontviewer.ui.core.dialog.FontInfoDialog
import com.oneui.fontviewer.ui.core.dialog.FontErrorDialog
import com.oneui.fontviewer.utils.FileUtils
import com.oneui.fontviewer.ui.core.anim.FormatBarAnimator
import com.oneui.fontviewer.ui.core.widget.drawable.TextDrawable

import kotlin.math.roundToInt

class FontViewerActivity : BaseActivity(), FontViewerFragment.OnFontChangedListener {

    private var toolbarLayout: ToolbarLayout? = null
    private var fontViewerFragment: FontViewerFragment? = null

    private var fabFontSize: FloatingActionButton? = null
    private var formatBar: View? = null

    var btnBold: View? = null
        private set
    var btnItalic: View? = null
        private set

    // أيقونتا bold/italic نفسهما (ImageView) بداخل حاوياتهما، نحتاجهما منفصلتين عن الحاويات
    // لتمريرهما إلى FormatBarAnimator كي يطبّق عليهما أنيميشن iconScale المتأخر فقط.
    private var iconBold: View? = null
    private var iconItalic: View? = null

    private var currentFontRealName: String? = null
    private var currentFontFileName: String? = null

    private var loadingDialog: ProgressDialog? = null
    private var loadingDialogShownAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // التحقق مما إذا كان الفتح من درج التنقل
        val isFromDrawer = intent.getBooleanExtra("is_from_drawer", false)

        // تشغيل الأنيميشن فقط إذا لم يكن الفتح من درج التنقل
        if (!isFromDrawer) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                overridePendingTransition(
                    R.anim.sesl_fragment_open_enter,
                    R.anim.sesl_fragment_open_exit,
                    getColor(R.color.oui_round_and_bgcolor)
                )
            } else {
                overridePendingTransition(R.anim.sesl_fragment_open_enter, R.anim.sesl_fragment_open_exit)
            }
        }

        setContentView(R.layout.activity_font_viewer)

        toolbarLayout = findViewById(R.id.toolbar_layout)
        fabFontSize = findViewById(R.id.fab_font_size)
        formatBar = findViewById(R.id.format_bar)
        btnBold = findViewById(R.id.btn_bold_container)
        btnItalic = findViewById(R.id.btn_italic_container)
        iconBold = findViewById(R.id.btn_bold)
        iconItalic = findViewById(R.id.btn_italic)

        fabFontSize?.visibility = View.INVISIBLE
        formatBar?.visibility = View.INVISIBLE

        toolbarLayout?.let { toolbar ->
            toolbar.setNavigationButtonTooltip(getString(R.string.sesl_action_bar_up_description))
            toolbar.setNavigationButtonOnClickListener { onBackPressed() }
        }

        if (savedInstanceState == null) {
            val fragment = FontViewerFragment()
            fontViewerFragment = fragment
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.font_viewer_container, fragment)
                .commitNow()
            loadFontFromIntent(intent)
        } else {
            fontViewerFragment = supportFragmentManager
                .findFragmentById(R.id.font_viewer_container) as? FontViewerFragment
        }

        Handler(Looper.getMainLooper()).postDelayed({ setupFab() }, 400)
    }

    private fun setupFab() {
        fabFontSize?.let { fab ->
            // FabStyle يضبط showMotionSpec على mtrl_fab_show_motion_spec، لذلك show() تشغّلها تلقائيًا.
            fab.show()
            fab.setOnClickListener {
                fontViewerFragment?.showFontSizeDialogPublic()
            }
        }
        formatBar?.let { bar ->
            // منطق إعادة بناء حركة ظهور الـ FAB (opacity + scale + iconScale المتأخر) انتقل
            // بالكامل إلى FormatBarAnimator لإعادة استخدامه ولتقليل حجم هذا الملف.
            FormatBarAnimator.showWithFabMotion(this, bar, iconBold, iconItalic)
        }
    }

    private fun loadFontFromIntent(intent: Intent?) {
        val fragment = fontViewerFragment
        if (intent == null || fragment == null) return

        val path = intent.getStringExtra(EXTRA_FONT_PATH)
        if (path.isNullOrEmpty()) return

        if (path.startsWith("content://")) {
            val fileName = intent.getStringExtra(EXTRA_FONT_FILE_NAME)
            fragment.loadFontFromUri(Uri.parse(path), fileName)
        } else {
            val realName = intent.getStringExtra(EXTRA_FONT_REAL_NAME)
            val fileName = intent.getStringExtra(EXTRA_FONT_FILE_NAME)
            val ttcIndex = intent.getIntExtra(EXTRA_TTC_INDEX, 0)
            val isSystemFont = intent.getBooleanExtra(EXTRA_IS_SYSTEM_FONT, false)
            val weightWidthLabel = intent.getStringExtra(EXTRA_WEIGHT_WIDTH_LABEL)
            fragment.loadFontFromPath(path, fileName, realName, ttcIndex, isSystemFont, weightWidthLabel)
        }
    }

    fun updateFabFontSizeText(size: Float) {
        fabFontSize?.let { fab ->
            val textColor = getColor(R.color.drawer_icon_color)
            val sizeText = size.roundToInt().toString()
            val fabTextSizeDp = if (sizeText.length >= 3) 19f else 24f
            fab.setImageDrawable(
                TextDrawable(
                    this,
                    sizeText,
                    fabTextSizeDp,
                    textColor
                )
            )
        }
    }

    override fun onFontChanged(fontRealName: String?, fontFileName: String?) {
        currentFontRealName = fontRealName
        currentFontFileName = fontFileName
        updateTitle()
    }

    override fun onFontCleared() {
        currentFontRealName = null
        currentFontFileName = null
        updateTitle()
    }

    private fun updateTitle() {
        val toolbar = toolbarLayout ?: return

        val title = if (!currentFontRealName.isNullOrEmpty()) {
            currentFontRealName
        } else if (!currentFontFileName.isNullOrEmpty()) {
            getString(R.string.unknown_font)
        } else {
            getString(R.string.drawer_font_viewer)
        }

        val fileName = currentFontFileName
        val subtitle = if (!fileName.isNullOrEmpty()) {
            FileUtils.removeExtension(fileName)
        } else {
            getString(R.string.font_viewer_select_description)
        }

        toolbar.setTitle(title)
        toolbar.setExpandedSubtitle(subtitle)
    }

    fun showFontMetaFromFragment() {
        val fragment = fontViewerFragment
        if (fragment == null || !fragment.hasFontSelected()) {
            showNoFontDialog()
            return
        }

        val meta = fragment.getFontMetadata()

        val isFontInvalid = currentFontRealName.isNullOrEmpty() || meta.isEmpty()
        if (isFontInvalid) {
            showFontInfoDialog(meta)
            return
        }

        val translationViewModel = ViewModelProvider(this)[FontTranslationViewModel::class.java]
        if (translationViewModel.isTranslationEnabled) {
            var isFinished = false

            Handler(Looper.getMainLooper()).postDelayed({
                if (!isFinished) showLoadingDialog()
            }, 250)

            translationViewModel.translateMetadata(meta, object : FontTranslationViewModel.Callback {
                override fun onComplete(translatedData: Map<String, String>) {
                    runOnUiThread {
                        isFinished = true
                        dismissLoadingDialogThenRun { showFontInfoDialog(translatedData) }
                    }
                }

                override fun onFailed(error: String?) {
                    runOnUiThread {
                        isFinished = true
                        dismissLoadingDialogThenRun {
                            if ("NO_INTERNET" == error) {
                                Toast.makeText(
                                    this@FontViewerActivity,
                                    R.string.toast_no_internet_connection,
                                    Toast.LENGTH_LONG
                                ).show()
                            } else if ("API_ERROR" == error) {
                                Toast.makeText(
                                    this@FontViewerActivity,
                                    R.string.toast_translation_api_error,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            showFontInfoDialog(meta)
                        }
                    }
                }
            })
        } else {
            showFontInfoDialog(meta)
        }
    }

    private fun showFontInfoDialog(metadata: Map<String, String>?) {
        val fragment = fontViewerFragment ?: return

        if (currentFontRealName.isNullOrEmpty() || metadata.isNullOrEmpty()) {
            FontErrorDialog.show(this)
            return
        }

        val fileName = fragment.getCurrentFontFileName()
        val path = fragment.originalFontPath

        val dialog = FontInfoDialog(this, metadata, fileName, path)
        dialog.show()
    }

    private fun showNoFontDialog() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.font_viewer_select_font))
            .setMessage(getString(R.string.font_viewer_no_font_selected))
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun showLoadingDialog() {
        dismissLoadingDialog()
        try {
            val dialog = ProgressDialog(this)
            loadingDialog = dialog
            dialog.setMessage(getString(R.string.translating))
            dialog.setCancelable(false)
            dialog.show()
            loadingDialogShownAt = System.currentTimeMillis()
        } catch (ignored: Exception) {
        }
    }

    private fun dismissLoadingDialog() {
        val dialog = loadingDialog
        if (dialog != null && dialog.isShowing) {
            try {
                dialog.dismiss()
            } catch (ignored: Exception) {
            }
            loadingDialog = null
        }
    }

    private fun dismissLoadingDialogThenRun(action: () -> Unit) {
        val dialog = loadingDialog
        if (dialog != null && dialog.isShowing) {
            val elapsed = System.currentTimeMillis() - loadingDialogShownAt
            val remaining = MIN_LOADING_DIALOG_MS - elapsed
            if (remaining > 0) {
                Handler(Looper.getMainLooper()).postDelayed({
                    dismissLoadingDialog()
                    action()
                }, remaining)
                return
            }
        }
        dismissLoadingDialog()
        action()
    }

    override fun finish() {
        super.finish()

        // التحقق مما إذا كان الفتح من درج التنقل
        val isFromDrawer = intent.getBooleanExtra("is_from_drawer", false)

        // تشغيل أنيميشن الخروج فقط إذا لم يكن الفتح من درج التنقل
        if (!isFromDrawer) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                overridePendingTransition(
                    R.anim.sesl_fragment_close_enter,
                    R.anim.sesl_fragment_close_exit,
                    getColor(R.color.oui_round_and_bgcolor)
                )
            } else {
                overridePendingTransition(R.anim.sesl_fragment_close_enter, R.anim.sesl_fragment_close_exit)
            }
        }
    }

    override fun onDestroy() {
        dismissLoadingDialog()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_FONT_PATH = "extra_font_path"
        const val EXTRA_FONT_REAL_NAME = "extra_font_real_name"
        const val EXTRA_FONT_FILE_NAME = "extra_font_file_name"
        const val EXTRA_TTC_INDEX = "extra_ttc_index"
        const val EXTRA_IS_SYSTEM_FONT = "extra_is_system_font"
        const val EXTRA_WEIGHT_WIDTH_LABEL = "extra_weight_width_label"

        private const val MIN_LOADING_DIALOG_MS = 500L
    }
}
