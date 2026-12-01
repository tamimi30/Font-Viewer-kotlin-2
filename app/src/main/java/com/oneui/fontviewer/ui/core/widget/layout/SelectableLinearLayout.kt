package com.oneui.fontviewer.ui.core.widget.layout

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout

import androidx.appcompat.widget.AppCompatCheckBox

import com.oneui.fontviewer.R
import com.oneui.fontviewer.ui.core.widget.drawable.SelectableAnimatedDrawable

class SelectableLinearLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private var selectedHighlightColor: ColorDrawable? = null
    private var checkMode = CHECK_MODE_CHECKBOX

    private var checkBox: CheckBox? = null
    private var checkDrawable: SelectableAnimatedDrawable? = null
    private var imageTarget: ImageView? = null
    private var imageTargetId = 0

    var isSelectionMode = false
        set(mode) {
            if (field == mode) return
            field = mode
            if (checkMode == CHECK_MODE_CHECKBOX) {

                checkBox?.visibility = if (mode) View.VISIBLE else View.GONE
            }
        }

    init {
        init(context, attrs, defStyleAttr, 0)
    }

    private fun init(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) {
        if (attrs != null) {
            val a = context.obtainStyledAttributes(attrs, R.styleable.SelectableLinearLayout, defStyleAttr, defStyleRes)
            val color = a.getColor(R.styleable.SelectableLinearLayout_selectedHighlightColor, Color.parseColor("#08000000"))
            selectedHighlightColor = ColorDrawable(color)
            checkMode = a.getInt(R.styleable.SelectableLinearLayout_checkMode, CHECK_MODE_CHECKBOX)

            if (checkMode == CHECK_MODE_CHECKBOX) {
                val spacing = a.getDimensionPixelSize(R.styleable.SelectableLinearLayout_checkableButtonSpacing, dpToPx(context, 14))
                val box = AppCompatCheckBox(context)
                val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                params.gravity = Gravity.CENTER_VERTICAL
                params.marginEnd = spacing
                params.marginStart = dpToPx(context, -4)
                box.layoutParams = params
                box.isClickable = false
                box.isLongClickable = false
                box.visibility = View.GONE
                box.background = null
                checkBox = box
                addView(box, 0)
            } else if (checkMode == CHECK_MODE_OVERLAY) {
                // ★ تم إصلاح الخطأ: الآن نقوم بإنشاء رسمة "علامة الصح" الأنيميشن ★
                checkDrawable = SelectableAnimatedDrawable.create(context, R.drawable.oui_des_list_item_selection_anim_selector, context.theme)

                if (a.hasValue(R.styleable.SelectableLinearLayout_cornerRadius)) {
                    checkDrawable?.setCornerRadius(a.getDimension(R.styleable.SelectableLinearLayout_cornerRadius, 0f))
                }
                imageTargetId = a.getResourceId(R.styleable.SelectableLinearLayout_targetImage, 0)
            }
            a.recycle()
        }
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        if (checkMode == CHECK_MODE_OVERLAY && imageTargetId != 0) {
            imageTarget = findViewById(imageTargetId)
            val target = imageTarget
            val drawable = checkDrawable
            if (target != null && drawable != null) {
                target.foreground = drawable
            }
        }
    }

    override fun setSelected(selected: Boolean) {
        setSelectedAnimate(selected)
        checkDrawable?.jumpToCurrentState()
    }

    fun setSelectedAnimate(isSelected: Boolean) {
        if (checkMode == CHECK_MODE_CHECKBOX && checkBox != null) {
            checkBox?.isChecked = isSelected
        } else if (checkMode == CHECK_MODE_OVERLAY && imageTarget != null) {
            imageTarget?.isSelected = isSelected
        }
        background = if (isSelected) selectedHighlightColor else null
    }

    private fun dpToPx(context: Context, dp: Int): Int {
        return (dp * context.resources.displayMetrics.density).toInt()
    }

    private companion object {
        const val CHECK_MODE_CHECKBOX = 0
        const val CHECK_MODE_OVERLAY = 1
    }
}
