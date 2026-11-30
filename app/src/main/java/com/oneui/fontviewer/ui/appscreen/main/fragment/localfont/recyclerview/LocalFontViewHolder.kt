package com.oneui.fontviewer.ui.appscreen.main.fragment.localfont.recyclerview

import android.graphics.Typeface
import android.view.View
import android.widget.ImageView
import android.widget.TextView

import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

import com.oneui.fontviewer.R
import com.oneui.fontviewer.ui.core.utils.FontLabelFormatter
import com.oneui.fontviewer.ui.appscreen.main.search.SearchHighlighter
import com.oneui.fontviewer.ui.core.widget.layout.SelectableLinearLayout

class LocalFontViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

    // @JvmField حتى يبقى الوصول المباشر من LocalFontListAdapter.java (holder.fontNameTextView) يعمل
    @JvmField
    val fontNameTextView: TextView = itemView.findViewById(R.id.font_item_name)

    @JvmField
    val weightWidthTextView: TextView? = itemView.findViewById(R.id.font_item_weight_width)

    @JvmField
    val selectableLayout: SelectableLinearLayout? = itemView.findViewById(R.id.selectable_layout)

    @JvmField
    val favoriteIconView: ImageView? = itemView.findViewById(R.id.font_item_favorite_icon)

    private var currentPath: String? = null
    private val originalTypeface: Typeface? = fontNameTextView.typeface

    private fun bindCore(
        displayName: String?,
        path: String?,
        isSearchActive: Boolean,
        searchQuery: String?,
        isLastOpened: Boolean,
        highlighter: SearchHighlighter,
        isSelectionMode: Boolean,
        isSelected: Boolean,
        weightWidthLabel: String?
    ) {
        this.currentPath = path
        itemView.tag = path

        selectableLayout?.let {
            it.setSelectionMode(isSelectionMode)
            it.setSelectedAnimate(isSelected)
        }

        updateLastOpenedHighlight(isLastOpened)

        if (isSearchActive && !searchQuery.isNullOrEmpty()) {
            fontNameTextView.text = highlighter.highlightText(displayName, searchQuery)
        } else {
            fontNameTextView.text = displayName
        }

        weightWidthTextView?.let {
            val formattedLabel: String? = FontLabelFormatter.formatLabel(itemView.context, weightWidthLabel)
            val label = if (!formattedLabel.isNullOrEmpty()) {
                formattedLabel
            } else {
                itemView.context.getString(R.string.unknown_font)
            }
            it.text = label
        }
    }


    fun bind(
        displayName: String?,
        path: String?,
        isSearchActive: Boolean,
        searchQuery: String?,
        isLastOpened: Boolean,
        highlighter: SearchHighlighter,
        isSelectionMode: Boolean,
        isSelected: Boolean,
        weightWidthLabel: String?
    ) {
        bindCore(
            displayName, path, isSearchActive, searchQuery, isLastOpened,
            highlighter, isSelectionMode, isSelected, weightWidthLabel
        )
    }


    fun setFavoriteIndicator(isFavorite: Boolean, animate: Boolean) {
        val icon = favoriteIconView ?: return

        icon.animate().cancel()

        if (animate) {
            val isCurrentlyVisible = icon.visibility == View.VISIBLE
            if (isFavorite && !isCurrentlyVisible) {
                icon.alpha = 0f
                icon.visibility = View.VISIBLE
                icon.animate().alpha(1f).setDuration(350).start()
            } else if (!isFavorite && isCurrentlyVisible) {
                icon.animate().alpha(0f).setDuration(350).withEndAction {
                    icon.visibility = View.INVISIBLE
                }.start()
            } else if (isFavorite && isCurrentlyVisible) {
                icon.alpha = 1f
            } else if (!isFavorite && !isCurrentlyVisible) {
                icon.alpha = 0f
            }
        } else {
            icon.visibility = if (isFavorite) View.VISIBLE else View.INVISIBLE
            icon.alpha = if (isFavorite) 1f else 0f
        }
    }


    fun updateLastOpenedHighlight(isLastOpened: Boolean) {
        val context = fontNameTextView.context
        if (isLastOpened) {
            val primaryColor = ContextCompat.getColor(context, R.color.sesl_primary_color_dark)
            fontNameTextView.setTextColor(primaryColor)
        } else {
            fontNameTextView.setTextColor(
                ContextCompat.getColor(context, R.color.primary_text_color)
            )
        }
    }


    fun setTypeface(typeface: Typeface?) {
        fontNameTextView.typeface = typeface ?: originalTypeface
    }

    fun setDefaultTypeface(typeface: Typeface?) {
        fontNameTextView.typeface = typeface ?: originalTypeface
    }

    // دالة (وليست خاصية) حتى يبقى holder.getTag() يعمل من LocalFontListAdapter.java
    fun getTag(): String? {
        return currentPath
    }
}
