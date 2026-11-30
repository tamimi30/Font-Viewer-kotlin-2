package com.oneui.fontviewer.ui.core.widget.scrollview

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration

import androidx.core.widget.NestedScrollView

import kotlin.math.abs

class OneUiNestedScrollView : NestedScrollView {

    private var mDownX = 0f
    private var mDownY = 0f
    private var mTouchSlop = 0

    constructor(context: Context) : this(context, null)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs) {
        mTouchSlop = ViewConfiguration.get(context).scaledTouchSlop
    }

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr) {
        mTouchSlop = ViewConfiguration.get(context).scaledTouchSlop
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                mDownX = ev.x
                mDownY = ev.y
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = abs(ev.x - mDownX)
                val dy = abs(ev.y - mDownY)

                // إذا كانت الحركة أفقية بوضوح، لا تعترض اللمسة إطلاقاً
                // ودع الأبناء (CustomHorizontalScrollView أو الـ Spinner) يتصرفون بها
                if (dx > mTouchSlop && dx > dy) {
                    return false
                }
            }
        }
        return super.onInterceptTouchEvent(ev)
    }
}
