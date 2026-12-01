package com.oneui.fontviewer.ui.core.widget.layout

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.TooltipCompat

import com.oneui.fontviewer.R

class SortByItemLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private var mSortTextView: TextView? = null
    private var mTextContainer: View? = null
    private var mOrderIcon: ImageView? = null
    private var mOrderContainer: View? = null
    private var mListener: OnSortChangeListener? = null

    enum class SortType {
        NAME, DATE, SIZE
    }

    private var mCurrentSortType = SortType.NAME
    private var mIsAscending = true

    fun interface OnSortChangeListener {
        fun onSortChanged(type: SortType, ascending: Boolean)
    }

    init {
        init(context)
    }

    private fun init(context: Context) {
        LayoutInflater.from(context).inflate(R.layout.view_sort_by_item, this, true)

        mSortTextView = findViewById(R.id.sort_current_text)
        mTextContainer = findViewById(R.id.sort_text_container)
        mOrderIcon = findViewById(R.id.sort_order_icon)
        mOrderContainer = findViewById(R.id.sort_order_container)

        setupClickListeners()

        updateUI()
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)

        mTextContainer?.isEnabled = enabled
        mOrderContainer?.isEnabled = enabled

        alpha = if (enabled) 1.0f else 0.4f
    }

    fun setupClickListeners() {
        mTextContainer?.let { container ->
            container.isClickable = true
            container.isFocusable = true
            container.setOnClickListener {
                if (isEnabled) showSortMenu()
            }
        }

        mOrderContainer?.let { container ->
            container.isClickable = true
            container.isFocusable = true

            container.setOnClickListener {
                if (isEnabled) {
                    mIsAscending = !mIsAscending
                    updateUI()
                    notifyListener()
                }
            }
        }
    }

    private fun showSortMenu() {
        val textContainer = mTextContainer ?: return

        val popup = PopupMenu(context, textContainer)
        popup.menuInflater.inflate(R.menu.menu_sort_options, popup.menu)

        when (mCurrentSortType) {
            SortType.NAME -> popup.menu.findItem(R.id.sort_by_name).isChecked = true
            SortType.DATE -> popup.menu.findItem(R.id.sort_by_date).isChecked = true
            SortType.SIZE -> popup.menu.findItem(R.id.sort_by_size).isChecked = true
        }

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.sort_by_name -> mCurrentSortType = SortType.NAME
                R.id.sort_by_date -> mCurrentSortType = SortType.DATE
                R.id.sort_by_size -> mCurrentSortType = SortType.SIZE
            }
            updateUI()
            notifyListener()
            true
        }

        popup.show()
    }

    private fun updateUI() {
        val sortTextView = mSortTextView ?: return
        val orderIcon = mOrderIcon ?: return
        val orderContainer = mOrderContainer

        when (mCurrentSortType) {
            SortType.NAME -> sortTextView.setText(R.string.sort_name)
            SortType.DATE -> sortTextView.setText(R.string.sort_date)
            SortType.SIZE -> sortTextView.setText(R.string.sort_size)
        }

        if (mIsAscending) {
            orderIcon.setImageResource(dev.oneuiproject.oneui.R.drawable.ic_oui_arrow_up)
            TooltipCompat.setTooltipText(orderContainer, context.getString(R.string.sort_ascending))
            orderContainer?.contentDescription = context.getString(R.string.sort_ascending)
        } else {
            orderIcon.setImageResource(dev.oneuiproject.oneui.R.drawable.ic_oui_arrow_down)
            TooltipCompat.setTooltipText(orderContainer, context.getString(R.string.sort_descending))
            orderContainer?.contentDescription = context.getString(R.string.sort_descending)
        }
    }

    fun setOnSortChangeListener(listener: OnSortChangeListener?) {
        this.mListener = listener
    }

    private fun notifyListener() {
        mListener?.onSortChanged(mCurrentSortType, mIsAscending)
    }

    fun setSortType(type: SortType) {
        this.mCurrentSortType = type
        updateUI()
    }

    fun setSortAscending(ascending: Boolean) {
        this.mIsAscending = ascending
        updateUI()
    }

}
