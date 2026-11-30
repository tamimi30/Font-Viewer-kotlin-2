package com.oneui.fontviewer.ui.appscreen.license

import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.util.Log
import android.view.MenuItem
import android.widget.TextView

import com.oneui.fontviewer.R
import com.oneui.fontviewer.ui.core.base.BaseActivity

import java.io.BufferedReader
import java.io.InputStreamReader

import dev.oneuiproject.oneui.layout.ToolbarLayout

class LicensesActivity : BaseActivity() {

    private var mToolbarLayout: ToolbarLayout? = null
    private var mLicenseTextView: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_licenses)

        initViews()
        loadLicenseText()
    }

    private fun initViews() {
        mToolbarLayout = findViewById(R.id.toolbar_layout)
        mLicenseTextView = findViewById(R.id.license_text_view)

        mToolbarLayout?.let { toolbar ->
            toolbar.setNavigationButtonTooltip(getString(R.string.sesl_action_bar_up_description))
            toolbar.setNavigationButtonOnClickListener { onBackPressed() }
        }

        // تفعيل استجابة الروابط عند الضغط عليها
        mLicenseTextView?.movementMethod = LinkMovementMethod.getInstance()
    }

    private fun loadLicenseText() {
        val licenseTextView = mLicenseTextView ?: return

        val text = StringBuilder()
        try {
            // قراءة الملف من مجلد raw
            val inputStream = resources.openRawResource(R.raw.license)
            val br = BufferedReader(InputStreamReader(inputStream, "UTF-8"))
            var line: String?
            while (br.readLine().also { line = it } != null) {
                text.append(line).append("\n")
            }
            br.close()
            inputStream.close()

            licenseTextView.text = text.toString()
        } catch (e: Exception) {
            Log.e(TAG, "Error reading license file", e)
            licenseTextView.text = "Error loading licenses."
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            onBackPressed()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    companion object {
        private const val TAG = "LicensesActivity"
    }
}
