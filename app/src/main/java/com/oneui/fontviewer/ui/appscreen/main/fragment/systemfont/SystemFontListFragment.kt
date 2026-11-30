package com.oneui.fontviewer.ui.appscreen.main.fragment.systemfont

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Parcelable
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup

import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.DefaultItemAnimator

import com.google.android.material.appbar.AppBarLayout

import com.oneui.fontviewer.ui.core.widget.layout.OneUiDrawerLayout

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

import com.oneui.fontviewer.ui.appscreen.main.navigation.drawer.DrawerListItem
import com.oneui.fontviewer.ui.appscreen.main.MainActivity
import com.oneui.fontviewer.data.common.model.FontItem
import com.oneui.fontviewer.data.common.list.FontFileInfo
import com.oneui.fontviewer.ui.appscreen.main.search.SearchFilterManager
import com.oneui.fontviewer.ui.appscreen.main.search.SearchViewModel
import com.oneui.fontviewer.ui.appscreen.main.sort.SortManager
import com.oneui.fontviewer.ui.core.widget.layout.SortByItemLayout
import com.oneui.fontviewer.ui.appscreen.main.list.UiStateManager
import com.oneui.fontviewer.ui.appscreen.main.list.ItemDecoration
import com.oneui.fontviewer.ui.appscreen.main.fragment.systemfont.recyclerview.SystemFontListAdapter
import com.oneui.fontviewer.R
import com.oneui.fontviewer.ui.core.viewmodel.FontPreviewSettingsViewModel
import com.oneui.fontviewer.data.systemfont.SystemFontInfo

class SystemFontListFragment : Fragment(), AppBarLayout.OnOffsetChangedListener {

    private lateinit var mContext: Context
    private var mRecyclerView: RecyclerView? = null
    private var mAdapter: SystemFontListAdapter? = null
    private var mFontSelectedListener: OnFontSelectedListener? = null
    private lateinit var mMainHandler: Handler
    private lateinit var mExecutor: ExecutorService
    private var mAppBarLayout: AppBarLayout? = null
    private var mDrawerLayout: OneUiDrawerLayout? = null

    private lateinit var mSearchManager: SearchFilterManager
    private lateinit var mSortManager: SortManager
    private lateinit var mUIManager: UiStateManager

    private lateinit var mViewModel: SystemFontListViewModel
    private lateinit var mSearchViewModel: SearchViewModel
    private lateinit var mSettingsViewModel: FontPreviewSettingsViewModel
    private var mCurrentFontsList: List<FontItem> = ArrayList()

    private var mIsFirstLoad = true

    private var mNeedsScrollRestore = false

    interface OnFontSelectedListener {
        fun onFontSelected(
            fontPath: String, realName: String?, fileName: String,
            ttcIndex: Int, weightWidthLabel: String?
        )
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        mContext = context
        if (context is OnFontSelectedListener) {
            mFontSelectedListener = context
        }

        initializeManagers()
        setupManagerListeners()
    }

    private fun initializeManagers() {
        mSearchManager = SearchFilterManager()

        mSortManager = SortManager(mContext, true)

        mUIManager = UiStateManager(mContext)
    }

    private fun setupManagerListeners() {
        mSearchManager.setSearchResultListener { _, empty ->
            mUIManager.updateEmptyView(empty, mSearchManager.isSearchActive)
        }

        mSortManager.setSortChangeListener { type, asc ->
            mAdapter?.setSortOptions(type, asc)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        setHasOptionsMenu(true)

        mMainHandler = Handler(Looper.getMainLooper())
        mExecutor    = Executors.newSingleThreadExecutor()

        initializeViewModels()

        if (state != null) {
            restoreInstanceState(state)
            mIsFirstLoad = state.getBoolean("is_first_load", true)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        menu.clear() 
        inflater.inflate(R.menu.menu_font_list_search, menu)

        val searchItem = menu.findItem(R.id.action_search_fonts)
        val mainActivity = activity as? MainActivity
        if (mainActivity != null && searchItem != null) {
            mainActivity.searchCoordinator.bindSearchMenuItem(searchItem)
        }

        super.onCreateOptionsMenu(menu, inflater)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return super.onOptionsItemSelected(item)
    }

    private fun initializeViewModels() {
        mViewModel         = ViewModelProvider(this).get(SystemFontListViewModel::class.java)
        mSearchViewModel   = ViewModelProvider(this).get(SearchViewModel::class.java)
        mSettingsViewModel = ViewModelProvider(this).get(FontPreviewSettingsViewModel::class.java)

        mViewModel.fontsLiveData.observe(this) { fonts ->
            if (fonts != null) {
                mCurrentFontsList = ArrayList(fonts)
                refreshAdapterData()
                updateMainActivityFontsCount(fonts.size)

                val pathsToPreload = ArrayList<String>()
                for (font in fonts) {
                    pathsToPreload.add(font.path)
                }
                mViewModel.preloadFonts(pathsToPreload)
            }
        }

        mViewModel.isLoadingLiveData.observe(this) { isLoading ->
            if (isLoading != null && isLoading) {
                mUIManager.showLoadingState()
            } else {
                mUIManager.hideLoadingState()
            }
        }

        mViewModel.isApiAvailableLiveData.observe(this) { isAvailable ->
            if (isAvailable != null && !isAvailable) {
                showUnsupportedView()
            }
        }

        mSearchViewModel.searchQueryLiveData.observe(this) { query ->
            if (query != null) {
                mSearchManager.filterFonts(query)
                mAdapter?.updateFilteredFonts(
                    mSearchManager.filteredFonts,
                    mSearchManager.currentSearchQuery
                )
            }
        }

        mSettingsViewModel.fontPreviewEnabled.observe(this) { enabled ->
            val adapter = mAdapter
            if (adapter != null && isAdded) {
                adapter.setFontPreviewEnabled(enabled) 
                Log.d(TAG, "Font preview setting changed: $enabled")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun restoreInstanceState(state: Bundle) {
        mUIManager.recyclerViewState = state.getParcelable<Parcelable>("recycler_state")

        if (mUIManager.recyclerViewState != null) {
            mNeedsScrollRestore = true
        }

        val sortType = state.getString("sort_type")
        if (sortType != null) {
            try {
                mUIManager.saveSortState(
                    SortByItemLayout.SortType.valueOf(sortType),
                    state.getBoolean("sort_asc", true)
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to restore sort state", e)
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_system_font_list, container, false)
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view, state)

        initializeViews(view)
        setupRecyclerView()
        setupAppBarLayout()


        if (mIsFirstLoad) {
            mViewModel.loadSystemFonts()
            mIsFirstLoad = false
        }
    }

    private fun initializeViews(view: View) {
        mRecyclerView = view.findViewById(R.id.system_font_recycler_view)
        mUIManager.setViews(
            null,
            view.findViewById(R.id.main_content_layout),
            view.findViewById(R.id.empty_view),
            null,
            mRecyclerView
        )

        mUIManager.setNoResultsTextView(view.findViewById(R.id.no_results_text))
        mUIManager.setEmptyIconView(view.findViewById(R.id.empty_icon))
    }

    private fun setupRecyclerView() {
        val recyclerView = mRecyclerView ?: return

        recyclerView.layoutManager = LinearLayoutManager(mContext)

        val adapter = SystemFontListAdapter(mContext, mExecutor, mViewModel)
        mAdapter = adapter

        adapter.setFontClickListener { fontPath, realName, fileName, ttcIndex, weightWidthLabel ->
            mViewModel.recordFontAccess(fontPath)

            mFontSelectedListener?.onFontSelected(
                fontPath, realName, fileName,
                ttcIndex, weightWidthLabel
            )

            mMainHandler.postDelayed({ mAdapter?.saveLastOpenedAndUpdate(fontPath) }, 400)
        }


        adapter.setSortChangeListener { type, asc ->
            mSortManager.setSortOptions(type, asc)
        }

        recyclerView.adapter = adapter

        adapter.updateSortOptionsOnly(
            mSortManager.currentSortType,
            mSortManager.isSortAscending
        )

        setupRecyclerViewAnimator()

        // الفواصل وزوايا القائمة تتولاها المكتبة عبر ItemDecoration،
        // حيث يُعامل شريط الفرز والـ Bottom space كـ Separator (أول خط، وآخر خط، والخط الوحيد، وعناصر المنتصف)
        recyclerView.addItemDecoration(ItemDecoration(mContext, SystemFontListAdapter.VIEW_TYPE_FONT))

        // fillBottom يملأ الفراغ تحت آخر عنصر وأثناء الأنيميشن بلون oui_round_and_bgcolor،
        // وزوايا آخر خط لا ترسمها المكتبة هنا لأن آخر عنصر عندها هو الـ Bottom space
        recyclerView.seslSetFillBottomEnabled(true)
        recyclerView.seslSetLastRoundedCorner(false)
        recyclerView.seslSetFastScrollerEnabled(false)
        recyclerView.seslSetIndexTipEnabled(false)
        recyclerView.seslSetGoToTopEnabled(true)
        recyclerView.seslSetSmoothScrollEnabled(true)
    }

    // الـ DefaultItemAnimator الافتراضي الذي ينشئه الـ RecyclerView بنفسه، نحتفظ به لإعادته بعد أن يُلغى عند إخفاء الـ Fragment
    private var mItemAnimator: DefaultItemAnimator? = null

    private fun setupRecyclerViewAnimator() {
        val recyclerView = mRecyclerView ?: return
        val currentAnimator = recyclerView.itemAnimator
        if (currentAnimator is DefaultItemAnimator) {
            mItemAnimator = currentAnimator
        }
        val itemAnimator = mItemAnimator ?: return
        itemAnimator.supportsChangeAnimations = false
        recyclerView.itemAnimator = itemAnimator
    }

    private fun setupAppBarLayout() {
        val hostActivity = activity
        if (hostActivity != null) {
            val drawer = hostActivity.findViewById<View>(R.id.drawer_layout)
            if (drawer is OneUiDrawerLayout) {
                mDrawerLayout = drawer
                val appBarLayout = drawer.appBarLayout
                mAppBarLayout = appBarLayout
                if (appBarLayout != null) {
                    appBarLayout.addOnOffsetChangedListener(this)
                    mUIManager.setAppBarLayout(appBarLayout)
                }
            }
        }
    }

    private fun showUnsupportedView() {
        val root = view ?: return
        val unsupportedView = root.findViewById<View>(R.id.unsupported_view)
        val mainContent     = root.findViewById<View>(R.id.main_content_layout)
        if (unsupportedView != null) unsupportedView.visibility = View.VISIBLE
        if (mainContent != null)     mainContent.visibility = View.GONE
    }

    private fun refreshAdapterData() {
        if (mCurrentFontsList.isEmpty()) {
            mSearchManager.updateFontsList(ArrayList())
            val adapter = mAdapter
            if (adapter != null) {
                adapter.updateFilteredFonts(ArrayList(), mSearchManager.currentSearchQuery)
                adapter.updateSortOptionsOnly(
                    mSortManager.currentSortType,
                    mSortManager.isSortAscending
                )
            }
            return
        }

        val rawFonts = ArrayList<FontFileInfo>()
        for (font in mCurrentFontsList) {
            rawFonts.add(
                FontFileInfo(
                    font.fileName,
                    font.path,
                    font.size,
                    font.lastModified,
                    font.realName
                )
            )
        }

        mSearchManager.updateFontsList(rawFonts)

        val adapter = mAdapter
        if (adapter != null) {
            adapter.setAllFontsInfo(convertItemsToSystemFontInfo(mCurrentFontsList))

            adapter.updateFilteredFonts(
                mSearchManager.filteredFonts,
                mSearchManager.currentSearchQuery
            )
            adapter.updateSortOptionsOnly(
                mSortManager.currentSortType,
                mSortManager.isSortAscending
            )
        }

        if (mNeedsScrollRestore) {
            mNeedsScrollRestore = false
            mMainHandler.post {
                if (isAdded && view != null) {
                    mUIManager.restoreRecyclerViewState()
                }
            }
        }
    }

    private fun convertItemsToSystemFontInfo(
            items: List<FontItem>): List<SystemFontInfo> {
        val result = ArrayList<SystemFontInfo>()
        for (item in items) {
            val info =
                SystemFontInfo(
                    item.fileName,
                    item.path,
                    item.size,
                    item.lastModified,
                    400,
                    0,
                    item.ttcIndex,
                    null
                )
            if (!item.realName.isNullOrEmpty()) {
                info.realName = item.realName
            }
            info.weightWidthLabel = item.weightWidthLabel
            result.add(info)
        }
        return result
    }


    fun onSearchStateChanged(isExpanded: Boolean) {
        if (::mSearchViewModel.isInitialized) {
            if (isExpanded) {
                mSearchViewModel.activateSearch()
            } else {
                mSearchViewModel.deactivateSearch()
            }
        }
    }

    fun filterFonts(query: String) {
        mSearchManager.filterFonts(query)
        mAdapter?.updateFilteredFonts(
            mSearchManager.filteredFonts,
            mSearchManager.currentSearchQuery
        )
    }

    fun resetFilter() {
        mSearchManager.resetFilter()
        mAdapter?.updateFilteredFonts(
            mSearchManager.filteredFonts,
            mSearchManager.currentSearchQuery
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mUIManager.saveRecyclerViewState()
        val recyclerState = mUIManager.recyclerViewState
        if (recyclerState != null) {
            outState.putParcelable("recycler_state", recyclerState)
        }
        outState.putString("sort_type", mSortManager.currentSortType.name)
        outState.putBoolean("sort_asc", mSortManager.isSortAscending)
        outState.putBoolean("is_first_load", mIsFirstLoad)
    }

    override fun onResume() {
        super.onResume()
        if (!isHidden) {
            updateMainActivityFontsCount(mCurrentFontsList.size)
        }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)

        setMenuVisibility(!hidden)
        if (!hidden && activity != null) {
            activity?.invalidateOptionsMenu() 
        }

        if (hidden) {
            // إعادة القائمة إلى الأعلى وهي مخفية، حتى تبدأ من الأعلى فعلياً
            // في المرة القادمة التي تُعرض فيها، دون أي قفزة مرئية
            mUIManager.scrollRecyclerViewToTop()

            mRecyclerView?.itemAnimator = null

            mSearchViewModel.deactivateSearch()
        } else {
            mAdapter?.smartUpdate()

            updateMainActivityFontsCount(mCurrentFontsList.size)

            mRecyclerView?.postDelayed({
                if (isAdded && !isHidden) {
                    setupRecyclerViewAnimator()
                }
            }, 100)
        }
    }

    private fun updateMainActivityFontsCount(count: Int) {
        (activity as? MainActivity)?.updateFontsCount(DrawerListItem.SYSTEM_FONTS, count)
    }

    override fun onOffsetChanged(bar: AppBarLayout, offset: Int) {
        mUIManager.updateEmptyViewPosition(offset)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        mAppBarLayout?.removeOnOffsetChangedListener(this)
        mAppBarLayout = null
        mDrawerLayout = null
        mRecyclerView = null
        mAdapter      = null
    }

    override fun onDetach() {
        super.onDetach()
        mFontSelectedListener = null
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::mMainHandler.isInitialized) mMainHandler.removeCallbacksAndMessages(null)
        if (::mExecutor.isInitialized)    mExecutor.shutdown()
    }

    companion object {
        private const val TAG = "SystemFontListFragment"
    }
}
