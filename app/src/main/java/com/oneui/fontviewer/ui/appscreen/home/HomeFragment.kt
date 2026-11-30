package com.oneui.fontviewer.ui.appscreen.home

import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView

import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.Fragment

import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.CollapsingToolbarLayout

import dev.oneuiproject.oneui.utils.internal.ToolbarLayoutUtils

import com.oneui.fontviewer.R

import kotlin.math.abs

class HomeFragment : Fragment() {

    private var mEnableBackToHeader = false
    private var mAppBarLayout: AppBarLayout? = null
    private lateinit var mCollapsingToolbar: CollapsingToolbarLayout
    private lateinit var mToolbar: Toolbar
    private var mSwipeUpContainer: View? = null
    private var mBottomContainer: ViewGroup? = null
    private val mHandler = Handler(Looper.getMainLooper())

    private var mOffsetListener: AppBarOffsetListener? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupToolbar()
        setupAppBar(resources.configuration)
        initContent(view)
    }

    private fun initContent(view: View) {
        val headerIcon: ImageView? = view.findViewById(R.id.header_app_icon)
        headerIcon?.setImageResource(R.drawable.ic_launcher)

        val bottomIcon: ImageView? = view.findViewById(R.id.bottom_app_icon)
        bottomIcon?.setImageResource(R.drawable.ic_launcher)

        try {
            val versionName = requireContext().packageManager
                .getPackageInfo(requireContext().packageName, 0).versionName
            val versionText = "Version $versionName"

            val headerVersion: TextView? = view.findViewById(R.id.about_header_app_version)
            headerVersion?.text = versionText

            val bottomVersion: TextView? = view.findViewById(R.id.about_bottom_app_version)
            bottomVersion?.text = versionText
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun initViews(view: View) {
        mAppBarLayout = view.findViewById(R.id.app_bar)
        mCollapsingToolbar = view.findViewById(R.id.collapsing_toolbar)
        mToolbar = view.findViewById(R.id.toolbar)
        mSwipeUpContainer = view.findViewById(R.id.swipe_up_container)
        mBottomContainer = view.findViewById(R.id.bottom_container)

        mOffsetListener = AppBarOffsetListener()
    }

    private fun setupToolbar() {
        if (activity is AppCompatActivity) {
            val activity = requireActivity() as AppCompatActivity
            activity.setSupportActionBar(mToolbar)
            if (activity.supportActionBar != null) {
                activity.supportActionBar!!.setDisplayHomeAsUpEnabled(true)
                activity.supportActionBar!!.setDisplayShowTitleEnabled(false)
            }
            mToolbar.setNavigationOnClickListener { activity.onBackPressed() }
        }
    }


    private fun setupAppBar(config: Configuration) {
        val appBarLayout = mAppBarLayout!!

        ToolbarLayoutUtils.hideStatusBarForLandscape(requireActivity(), config.orientation)
        ToolbarLayoutUtils.updateListBothSideMargin(requireActivity(), mBottomContainer)

        if (config.orientation != Configuration.ORIENTATION_LANDSCAPE && !isInMultiWindowMode()) {
            appBarLayout.seslSetCustomHeightProportion(true, 0.5f)
            mEnableBackToHeader = true

            if (mOffsetListener != null) {
                appBarLayout.removeOnOffsetChangedListener(mOffsetListener)
                appBarLayout.addOnOffsetChangedListener(mOffsetListener)
            }

            appBarLayout.setExpanded(true, false)

            if (mSwipeUpContainer != null) {
                mSwipeUpContainer!!.visibility = View.VISIBLE
                val lp = mSwipeUpContainer!!.layoutParams
                lp.height = resources.displayMetrics.heightPixels / 2
            }
        } else {
            if (mOffsetListener != null) {
                appBarLayout.removeOnOffsetChangedListener(mOffsetListener)
            }

            appBarLayout.setExpanded(false, false)
            mEnableBackToHeader = false
            appBarLayout.seslSetCustomHeightProportion(true, 0f)

            if (mBottomContainer != null) {
                mBottomContainer!!.alpha = 1f
            }
            if (mSwipeUpContainer != null) {
                mSwipeUpContainer!!.visibility = View.GONE
            }
        }
    }



    fun handleBackPressed(): Boolean {
        if (mEnableBackToHeader && mAppBarLayout != null && mAppBarLayout!!.seslIsCollapsed()) {
            mAppBarLayout!!.setExpanded(true, true)
            return true
        }
        return false
    }



    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        setupAppBar(newConfig)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        if (mAppBarLayout != null && mOffsetListener != null) {
            mAppBarLayout!!.removeOnOffsetChangedListener(mOffsetListener)
        }
        mHandler.removeCallbacksAndMessages(null)
    }

    private fun isInMultiWindowMode(): Boolean {
        return requireActivity().isInMultiWindowMode
    }

    private inner class AppBarOffsetListener : AppBarLayout.OnOffsetChangedListener {
        override fun onOffsetChanged(appBarLayout: AppBarLayout, verticalOffset: Int) {
            val totalScrollRange = appBarLayout.totalScrollRange
            val absOffset = abs(verticalOffset)

            if (mSwipeUpContainer != null) {
                if (absOffset >= totalScrollRange / 2) {
                    mSwipeUpContainer!!.alpha = 0f
                } else if (absOffset == 0) {
                    mSwipeUpContainer!!.alpha = 1f
                } else {
                    val offsetAlpha = (appBarLayout.y / totalScrollRange)
                    var arrowAlpha = 1 - (offsetAlpha * -3)

                    if (arrowAlpha < 0) {
                        arrowAlpha = 0f
                    } else if (arrowAlpha > 1) {
                        arrowAlpha = 1f
                    }
                    mSwipeUpContainer!!.alpha = arrowAlpha
                }
            }

            if (mBottomContainer != null) {
                val alphaRange = mCollapsingToolbar.height * 0.143f
                val layoutPosition = abs(appBarLayout.top).toFloat()
                var bottomAlpha = (150.0f / alphaRange) * (layoutPosition - (mCollapsingToolbar.height * 0.35f))

                if (bottomAlpha < 0) {
                    bottomAlpha = 0f
                } else if (bottomAlpha >= 255) {
                    bottomAlpha = 255f
                }

                mBottomContainer!!.alpha = bottomAlpha / 255
            }
        }
    }
}
