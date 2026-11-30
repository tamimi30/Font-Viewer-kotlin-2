package com.oneui.fontviewer.ui.appscreen.main.fragment.localfont.recyclerview

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Spanned
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SectionIndexer

import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SortedList

import com.oneui.fontviewer.R
import com.oneui.fontviewer.data.common.list.FontFileInfo
import com.oneui.fontviewer.ui.appscreen.main.fragment.localfont.LocalFontListViewModel
import com.oneui.fontviewer.ui.appscreen.main.search.SearchHighlighter
import com.oneui.fontviewer.ui.appscreen.main.sort.SortHeaderViewHolder
import com.oneui.fontviewer.ui.core.widget.layout.SortByItemLayout
import com.oneui.fontviewer.data.localfont.model.FontFileInfoWithMetadata

import java.util.Locale
import java.util.concurrent.ExecutorService

class LocalFontListAdapter @JvmOverloads constructor(
    private val context: Context,
    private val executor: ExecutorService?,
    private val viewModel: LocalFontListViewModel,
    private val isFavoritesList: Boolean = false
) : RecyclerView.Adapter<RecyclerView.ViewHolder>(), SectionIndexer {

    companion object {
        const val VIEW_TYPE_HEADER = 0
        const val VIEW_TYPE_FONT   = 1
        const val VIEW_TYPE_SPACE  = 2

        private const val PAYLOAD_UPDATE_HIGHLIGHT = "UPDATE_HIGHLIGHT"

        private const val PAYLOAD_UPDATE_FAVORITE  = "UPDATE_FAVORITE"

        private const val PAYLOAD_UPDATE_SELECTION = "UPDATE_SELECTION"

        private const val PAYLOAD_UPDATE_LAST_OPENED = "UPDATE_LAST_OPENED"
    }

    private val highlighter = SearchHighlighter(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recyclerView: RecyclerView? = null

    private var mIsFontPreviewEnabled = viewModel.isFontPreviewEnabled()

    private val mSortedList: SortedList<FontFileInfo> = SortedList(
        FontFileInfo::class.java,
        FontSortedListCallback()
    )

    private val fontsMetadataMap = HashMap<String, FontFileInfoWithMetadata>()
    private var currentSearchQuery: String = ""

    private val sections = ArrayList<String>()
    private val sectionPositions = ArrayList<Int>()
    private val positionSections = ArrayList<Int>()

    private var currentSortType = SortByItemLayout.SortType.NAME
    private var currentSortAscending = true

    private var isSelectionMode = false

    // التحديد مرتبط بمسار الملف وليس بموضعه في القائمة، حتى لا يتحدد عنصر آخر
    // إذا تغير ترتيب القائمة أثناء وضع التحديد (مثلاً بعد استخراج الأسماء الحقيقية وإعادة الفرز)
    private val selectedPaths = HashSet<String>()

    // يُستدعى عندما يُحذف من التحديد عنصر لم يعد موجوداً في القائمة، ليُحدّث مدير التحديد العدّاد
    private var onSelectionPrunedListener: Runnable? = null

    private var fontClickListener: OnFontClickListener? = null
    private var sortChangeListener: SortByItemLayout.OnSortChangeListener? = null
    private var selectionListener: OnSelectionListener? = null

    private var favoriteStatusProvider: FavoriteStatusProvider? = null

    private inner class FontSortedListCallback : SortedList.Callback<FontFileInfo>() {

        override fun compare(a: FontFileInfo?, b: FontFileInfo?): Int {
            return compareItems(a, b)
        }

        override fun areItemsTheSame(a: FontFileInfo, b: FontFileInfo): Boolean {
            return a.path == b.path
        }

        override fun areContentsTheSame(a: FontFileInfo, b: FontFileInfo): Boolean {
            return a.name == b.name &&
                   a.size == b.size &&
                   a.lastModified == b.lastModified
        }

        override fun onInserted(position: Int, count: Int) {
            notifyItemRangeInserted(position + 1, count)
        }

        override fun onRemoved(position: Int, count: Int) {
            notifyItemRangeRemoved(position + 1, count)
        }

        override fun onMoved(fromPosition: Int, toPosition: Int) {
            notifyItemMoved(fromPosition + 1, toPosition + 1)
        }

        override fun onChanged(position: Int, count: Int) {
            notifyItemRangeChanged(position + 1, count)
        }
    }

    private fun compareItems(a: FontFileInfo?, b: FontFileInfo?): Int {
        if (a == null) return 1
        if (b == null) return -1
        val result = when (currentSortType) {
            SortByItemLayout.SortType.DATE -> a.lastModified.compareTo(b.lastModified)
            SortByItemLayout.SortType.SIZE -> a.size.compareTo(b.size)
            else -> {
                val nameA = a.displayName ?: ""
                val nameB = b.displayName ?: ""
                nameA.compareTo(nameB, ignoreCase = true)
            }
        }
        return if (currentSortAscending) result else -result
    }

    class SpaceViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        init {
            itemView.isFocusable = false
            itemView.isClickable = false
        }
    }

    fun interface OnFontClickListener {
        fun onFontClick(
            fontPath: String, realName: String?, fileName: String,
            ttcIndex: Int, weightWidthLabel: String?
        )
    }

    interface OnSelectionListener {
        fun onStartSelection(position: Int)
        fun onToggleSelection(position: Int)
    }

    fun interface FavoriteStatusProvider {
        fun isFavorited(fontPath: String): Boolean
    }

    init {
        setHasStableIds(true)
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        this.recyclerView = recyclerView
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        this.recyclerView = null
    }


    fun setFontClickListener(listener: OnFontClickListener?)                  { this.fontClickListener = listener }
    fun setSortChangeListener(l: SortByItemLayout.OnSortChangeListener?)       { this.sortChangeListener = l }
    fun setSelectionListener(listener: OnSelectionListener?)                   { this.selectionListener = listener }

    fun setFavoriteStatusProvider(provider: FavoriteStatusProvider?) {
        this.favoriteStatusProvider = provider
    }

    fun setOnSelectionPrunedListener(listener: Runnable?) {
        this.onSelectionPrunedListener = listener
    }

    fun setFontPreviewEnabled(enabled: Boolean) {
        if (this.mIsFontPreviewEnabled != enabled) {
            this.mIsFontPreviewEnabled = enabled
            val rv = recyclerView
            if (rv != null && !rv.isComputingLayout) {
                notifyItemRangeChanged(1, mSortedList.size())
            } else {
                notifyDataSetChanged()
            }
        }
    }

    fun saveLastOpenedAndUpdate(path: String) {
        viewModel.saveLastOpenedFont(isFavoritesList, path)
        smartUpdate()
    }


    fun setSelectionMode(enabled: Boolean) {
        this.isSelectionMode = enabled
        if (!enabled) selectedPaths.clear()
        notifyItemRangeChanged(0, itemCount, PAYLOAD_UPDATE_SELECTION)
    }

    fun setItemSelected(position: Int, selected: Boolean) {
        val path = getFilePath(position) ?: return
        if (selected) selectedPaths.add(path)
        else selectedPaths.remove(path)
        notifyItemChanged(position, PAYLOAD_UPDATE_SELECTION)
    }

    fun clearSelection() { selectedPaths.clear() }

    fun isItemSelected(position: Int): Boolean {
        val path = getFilePath(position)
        return path != null && selectedPaths.contains(path)
    }

    fun getSelectedCount(): Int = selectedPaths.size

    // مسارات العناصر المحددة بترتيب ظهورها في القائمة
    fun getSelectedPaths(): List<String> {
        val result = ArrayList<String>(selectedPaths.size)
        if (selectedPaths.isEmpty()) return result
        for (i in 0 until mSortedList.size()) {
            val path = mSortedList[i].path
            if (selectedPaths.contains(path)) result.add(path)
        }
        return result
    }

    // يزيل من التحديد أي مسار لم يعد موجوداً في القائمة بعد تحديثها
    private fun pruneSelection() {
        if (selectedPaths.isEmpty()) return

        val present = HashSet<String>()
        for (i in 0 until mSortedList.size()) {
            present.add(mSortedList[i].path)
        }

        if (selectedPaths.retainAll(present)) {
            onSelectionPrunedListener?.run()
        }
    }

    fun getFilePath(position: Int): String? {
        if (position > 0 && position <= mSortedList.size())
            return mSortedList[position - 1].path
        return null
    }

    fun findPositionByPath(path: String?): Int {
        if (path == null) return -1
        for (i in 0 until mSortedList.size())
            if (path == mSortedList[i].path) return i + 1
        return -1
    }

    fun notifyAllFavoritesChanged() {
        val size = mSortedList.size()
        if (size > 0) notifyItemRangeChanged(1, size, PAYLOAD_UPDATE_FAVORITE)
    }

    fun updateFilteredFonts(fonts: List<FontFileInfo>?, searchQuery: String?) {
        val oldQuery = this.currentSearchQuery
        this.currentSearchQuery = searchQuery ?: ""
        val newList: List<FontFileInfo> = fonts ?: ArrayList()

        mSortedList.replaceAll(newList)
        pruneSelection()
        buildSections()

        if (this.currentSearchQuery != oldQuery) {
            refreshSearchHighlight()
        }
    }

    /**
     * يعيد تمييز نص البحث على العناصر الباقية بعد تغيّر الاستعلام، دون أن يُلغي أنيميشن ظهور العناصر الجديدة.
     *
     * السبب: أي notifyItemRangeChanged على عنصر يجري إظهاره الآن يجعل DefaultItemAnimator ينفّذ
     * animateChange ← animateMove ← resetAnimation ← endAnimation، فيُلغي أنيميشن الظهور (alpha من 0 إلى 1)
     * ويضبط الشفافية على 1 فوراً، فتظهر العناصر فجأة بينما تختفي تدريجياً بشكل صحيح.
     * لذلك:
     *  - العناصر المعروضة حالياً تُحدَّث مباشرة على الـ ViewHolder دون أي إشعار للـ RecyclerView.
     *  - العناصر غير المعروضة (قد تكون محفوظة في الـ cache بتمييز قديم) ليس لها View الآن،
     *    فيُرسل لها إشعار عادي ولا يتأثر به أي أنيميشن.
     *  - العناصر الجديدة لا تحتاج شيئاً، لأنها تُربط (bind) بالاستعلام الجديد مباشرة.
     */
    private fun refreshSearchHighlight() {
        val size = mSortedList.size()
        val rv = recyclerView
        if (size == 0 || rv == null || rv.isComputingLayout) return

        // مواضع العناصر المعروضة حالياً (1..size)، المحسوبة مع التعديلات المعلّقة على الـ Adapter
        val isAttached = BooleanArray(size + 1)

        for (i in 0 until rv.childCount) {
            val vh = rv.getChildViewHolder(rv.getChildAt(i))
            if (vh !is LocalFontViewHolder) continue

            val position = vh.bindingAdapterPosition
            if (position < 1 || position > size) continue

            isAttached[position] = true
            applyHighlight(vh, mSortedList[position - 1])
        }

        var runStart = -1
        for (position in 1..(size + 1)) {
            val needsNotify = position <= size && !isAttached[position]
            if (needsNotify) {
                if (runStart == -1) runStart = position
            } else if (runStart != -1) {
                notifyItemRangeChanged(runStart, position - runStart, PAYLOAD_UPDATE_HIGHLIGHT)
                runStart = -1
            }
        }
    }

    private fun applyHighlight(holder: LocalFontViewHolder, fontInfo: FontFileInfo) {
        val isSearchActive = currentSearchQuery.isNotEmpty()
        val displayName = fontInfo.displayName

        if (isSearchActive) {
            val highlighted = highlighter.highlightText(displayName, currentSearchQuery)
            holder.fontNameTextView.text = highlighted
        } else {
            val curr = holder.fontNameTextView.text
            if (curr is Spanned || !displayName.contentEquals(curr)) {
                holder.fontNameTextView.text = displayName
            }
        }

        var isLastOpened = viewModel.isLastOpenedFont(isFavoritesList, fontInfo.path)
        if (isSearchActive) isLastOpened = false
        holder.updateLastOpenedHighlight(isLastOpened)
    }

    fun setSortOptions(sortType: SortByItemLayout.SortType, ascending: Boolean) {
        this.currentSortType = sortType
        this.currentSortAscending = ascending

        val size = mSortedList.size()
        val snapshot = ArrayList<FontFileInfo>(size)
        for (i in 0 until size) snapshot.add(mSortedList[i])

        mSortedList.replaceAll(snapshot)
        buildSections()

        recyclerView?.post {
            val rv = recyclerView
            if (rv != null && !rv.isComputingLayout) {
                notifyItemChanged(0)
            }
        }
    }

    fun updateSortOptionsOnly(sortType: SortByItemLayout.SortType, ascending: Boolean) {
        this.currentSortType = sortType
        this.currentSortAscending = ascending
        notifyItemChanged(0)
    }

    fun setAllFontsMetadata(metadata: List<FontFileInfoWithMetadata>?) {
        fontsMetadataMap.clear()
        if (metadata != null)
            for (item in metadata)
                fontsMetadataMap[item.path] = item
    }

    fun smartUpdate() {
        buildSections()
        val size = mSortedList.size()
        if (size > 0) {
            val rv = recyclerView
            if (rv != null) {
                rv.post {
                    val current = recyclerView
                    if (current != null && !current.isComputingLayout) {
                        notifyItemRangeChanged(1, size, PAYLOAD_UPDATE_LAST_OPENED)
                        notifyItemRangeChanged(1, size, PAYLOAD_UPDATE_HIGHLIGHT)
                    }
                }
            } else {
                notifyItemRangeChanged(1, size, PAYLOAD_UPDATE_LAST_OPENED)
                notifyItemRangeChanged(1, size, PAYLOAD_UPDATE_HIGHLIGHT)
            }
        } else {
            notifyDataSetChanged()
        }
    }


    private fun buildSections() {
        sections.clear()
        sectionPositions.clear()
        positionSections.clear()

        for (i in 0 until mSortedList.size()) {
            val name = mSortedList[i].displayName
            var letter = if (!name.isNullOrEmpty()) name.substring(0, 1).uppercase(Locale.getDefault()) else "#"
            if (!Character.isLetter(letter[0])) letter = "#"

            if (sections.isEmpty() || sections.last() != letter) {
                sections.add(letter)
                sectionPositions.add(i + 1)
            }
            positionSections.add(sections.size - 1)
        }
    }

    private fun getFontMetadataForPath(path: String): FontFileInfoWithMetadata? {
        return fontsMetadataMap[path]
    }


    override fun getItemCount(): Int = mSortedList.size() + 2

    override fun getItemViewType(position: Int): Int {
        if (position == 0) return VIEW_TYPE_HEADER
        if (position == itemCount - 1) return VIEW_TYPE_SPACE
        return VIEW_TYPE_FONT
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(context)

        if (viewType == VIEW_TYPE_HEADER) {
            return SortHeaderViewHolder(inf.inflate(R.layout.sort_header_item, parent, false))
        }

        if (viewType == VIEW_TYPE_SPACE) {
            return SpaceViewHolder(inf.inflate(R.layout.bottom_space_item, parent, false))
        }

        return LocalFontViewHolder(inf.inflate(R.layout.font_list_item, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is SortHeaderViewHolder) {
            holder.bind(currentSortType, currentSortAscending, sortChangeListener)
            holder.setSortEnabled(!isSelectionMode)
        } else if (holder is LocalFontViewHolder) {
            bindLocalFontViewHolder(holder, mSortedList[position - 1], position)
        }
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder, position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.isNotEmpty()) {
            val isSearchActive = currentSearchQuery.isNotEmpty()
            // التمييز يُعاد فقط عند طلبه صراحةً عبر PAYLOAD_UPDATE_HIGHLIGHT،
            // حتى لا يُعاد ضبط النص مع كل تحديث للتحديد أو المفضلة
            if (payloads.contains(PAYLOAD_UPDATE_HIGHLIGHT) && holder is LocalFontViewHolder) {
                applyHighlight(holder, mSortedList[position - 1])
            }

            if (payloads.contains(PAYLOAD_UPDATE_FAVORITE) && holder is LocalFontViewHolder) {
                val fontInfo = mSortedList[position - 1]
                val isFavorited = favoriteStatusProvider?.isFavorited(fontInfo.path) == true
                holder.setFavoriteIndicator(isFavorited, true)
            }

            if (payloads.contains(PAYLOAD_UPDATE_SELECTION)) {
                if (holder is LocalFontViewHolder) {
                    holder.selectableLayout?.let { layout ->
                        layout.setSelectionMode(isSelectionMode)
                        layout.setSelectedAnimate(isItemSelected(position))
                    }
                } else if (holder is SortHeaderViewHolder) {
                    holder.setSortEnabled(!isSelectionMode)
                }
            }

            if (payloads.contains(PAYLOAD_UPDATE_LAST_OPENED) && holder is LocalFontViewHolder) {
                val fontInfo = mSortedList[position - 1]
                var isLastOpened = viewModel.isLastOpenedFont(isFavoritesList, fontInfo.path)

                if (isSearchActive) isLastOpened = false

                holder.updateLastOpenedHighlight(isLastOpened)
            }

        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    private fun bindLocalFontViewHolder(holder: LocalFontViewHolder, fontInfo: FontFileInfo, position: Int) {
        val fileName    = fontInfo.name
        val path        = fontInfo.path
        val displayName = fontInfo.displayName

        val metadata = getFontMetadataForPath(path)
        val realName = metadata?.realName

        val weightWidthLabel = metadata?.weightWidthLabel

        val isSearchActive = currentSearchQuery.isNotEmpty()
        var isLastOpened   = viewModel.isLastOpenedFont(isFavoritesList, path)

        if (isSearchActive) isLastOpened = false

        holder.bind(displayName, path, isSearchActive, currentSearchQuery,
                    isLastOpened, highlighter, isSelectionMode, isItemSelected(position),
                    weightWidthLabel)

        val isFavorited = favoriteStatusProvider?.isFavorited(path) == true
        holder.setFavoriteIndicator(isFavorited, false)

        if (mIsFontPreviewEnabled) loadFontPreview(holder, path)
        else holder.setDefaultTypeface(null)

        holder.itemView.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos == RecyclerView.NO_POSITION) return@setOnClickListener
            if (isSelectionMode) {
                selectionListener?.onToggleSelection(pos)
            } else {
                fontClickListener?.onFontClick(path, realName, fileName, 0, weightWidthLabel)
            }
        }

        holder.itemView.setOnLongClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos == RecyclerView.NO_POSITION) return@setOnLongClickListener false
            selectionListener?.let { listener ->
                if (!isSelectionMode) {
                    listener.onStartSelection(pos)
                } else {
                    listener.onToggleSelection(pos)
                }
            }
            recyclerView?.seslStartLongPressMultiSelection()
            true
        }
    }

    private fun loadFontPreview(holder: LocalFontViewHolder, path: String) {
        val cached: Typeface? = viewModel.getCachedTypeface(path)

        if (cached != null) {
            holder.setTypeface(cached)
        } else {
            holder.setDefaultTypeface(null)
            if (executor != null && !executor.isShutdown) {
                executor.execute {
                    val loaded: Typeface? = viewModel.loadTypeface(path)
                    if (loaded != null) {
                        mainHandler.post {
                            if (!viewModel.isFontPreviewEnabled()) return@post
                            if (path == holder.tag) holder.setTypeface(loaded)
                        }
                    }
                }
            }
        }
    }

    override fun getItemId(position: Int): Long {
        if (position == 0) return "HEADER".hashCode().toLong()
        if (position == itemCount - 1) return "SPACE".hashCode().toLong()
        return mSortedList[position - 1].path.hashCode().toLong()
    }


    override fun getSections(): Array<Any> = sections.toTypedArray<Any>()

    override fun getPositionForSection(sectionIndex: Int): Int {
        if (sectionIndex < 0 || sectionIndex >= sectionPositions.size) return 0
        return sectionPositions[sectionIndex]
    }

    override fun getSectionForPosition(position: Int): Int {
        if (position <= 0) return 0
        if (position >= itemCount - 1)
            return if (positionSections.isEmpty()) 0 else positionSections[positionSections.size - 1]
        val adj = position - 1
        if (adj < 0 || adj >= positionSections.size) return 0
        return positionSections[adj]
    }
}
