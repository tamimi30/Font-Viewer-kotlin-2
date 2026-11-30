package com.oneui.fontviewer.ui.appscreen.main.fragment.trash

import android.content.Context
import android.content.DialogInterface
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView

import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.DefaultItemAnimator

import com.google.android.material.appbar.AppBarLayout

import dev.oneuiproject.oneui.dialog.ProgressDialog
import com.oneui.fontviewer.ui.core.widget.layout.OneUiDrawerLayout

import com.oneui.fontviewer.R
import com.oneui.fontviewer.ui.appscreen.main.navigation.drawer.DrawerListItem
import com.oneui.fontviewer.ui.appscreen.main.MainActivity
import com.oneui.fontviewer.data.common.model.FontItem
import com.oneui.fontviewer.ui.core.dialog.ActionDialogs
import com.oneui.fontviewer.ui.appscreen.main.list.UiStateManager
import com.oneui.fontviewer.ui.appscreen.main.list.ItemDecoration
import com.oneui.fontviewer.ui.appscreen.main.fragment.trash.manager.TrashSelectionManager
import com.oneui.fontviewer.ui.appscreen.main.fragment.trash.recyclerview.TrashListAdapter
import com.oneui.fontviewer.service.BatchOperationState
import com.oneui.fontviewer.service.OperationNotifications
import com.oneui.fontviewer.data.trash.model.OperationType

class TrashFragment : Fragment(), AppBarLayout.OnOffsetChangedListener {

    companion object {
        private const val TAG = "TrashFragment"
    }

    private lateinit var mContext: Context
    private lateinit var mMainHandler: Handler

    private var mRecyclerView: RecyclerView? = null
    private var mMainContentLayout: View? = null
    private var mEmptyView: View? = null

    private var mDrawerLayout: OneUiDrawerLayout? = null
    private var mAppBarLayout: AppBarLayout? = null

    private var mAdapter: TrashListAdapter? = null
    private var mSelectionManager: TrashSelectionManager? = null
    private lateinit var mViewModel: TrashViewModel

    private lateinit var mUIManager: UiStateManager

    private var mCurrentProgressDialog: ProgressDialog? = null

    private var mIsDialogHidden = false

    private var mIsBatchOperationRunning = false

    // هل عُرضت في هذه الواجهة قائمة سلة محذوفات واحدة على الأقل؟ نؤجّل تحديثات القائمة أثناء العملية الجارية
    // فقط بعد عرض أول قائمة، حتى لا تبقى الواجهة بلا قائمة ولا رسالة عند إعادة إنشائها
    private var mHasAppliedTrash = false

    private var mPendingTrashUpdate: List<FontItem>? = null

    private var mPendingTrashCount: Int? = null

    private var mTrashCount = 0

    override fun onAttach(context: Context) {
        super.onAttach(context)
        mContext = context

        mUIManager = UiStateManager(mContext)
        mUIManager.setDefaultEmptyMessage(R.string.trash_empty_description)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setHasOptionsMenu(true)

        mMainHandler = Handler(Looper.getMainLooper())
        mViewModel   = ViewModelProvider(this)[TrashViewModel::class.java]
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        menu.clear()
        inflater.inflate(R.menu.menu_trash_more, menu)

        super.onCreateOptionsMenu(menu, inflater)
    }

    override fun onPrepareOptionsMenu(menu: Menu) {
        super.onPrepareOptionsMenu(menu)

        val emptyTrashItem = menu.findItem(R.id.action_empty_trash)
        if (emptyTrashItem != null) {
            val shouldShow = (mTrashCount > 0) && !mIsBatchOperationRunning

            emptyTrashItem.isVisible = shouldShow
            emptyTrashItem.isEnabled = shouldShow
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_empty_trash) {
            handleEmptyTrash()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_trash, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        setupDrawerLayout()
        setupRecyclerView()
        initSelectionManager()
        setupViewModelObservers()
    }


    private fun initViews(view: View) {
        mRecyclerView      = view.findViewById(R.id.trash_recycler_view)
        mMainContentLayout = view.findViewById(R.id.main_content_layout)
        mEmptyView         = view.findViewById(R.id.empty_view)

        val emptyTitleView = view.findViewById<TextView>(R.id.empty_title)
        val emptyTextView  = view.findViewById<TextView>(R.id.empty_text)

        mUIManager.setViews(mEmptyView, emptyTextView, mRecyclerView)
        mUIManager.setEmptyTitleView(emptyTitleView)
    }

    private fun setupDrawerLayout() {
        val activity = activity ?: return
        val drawerView = activity.findViewById<View>(R.id.drawer_layout)
        if (drawerView is OneUiDrawerLayout) {
            mDrawerLayout = drawerView
            val appBarLayout = drawerView.appBarLayout
            mAppBarLayout = appBarLayout
            if (appBarLayout != null) {
                appBarLayout.addOnOffsetChangedListener(this)

                mUIManager.setAppBarLayout(appBarLayout)
            }
        }
    }

    private fun setupRecyclerView() {
        val recyclerView = mRecyclerView ?: return

        val adapter = TrashListAdapter(mContext)
        mAdapter = adapter

        recyclerView.layoutManager = LinearLayoutManager(mContext)
        recyclerView.adapter = adapter

        // الفواصل وزوايا القائمة تتولاها المكتبة عبر ItemDecoration،
        // حيث يُعامل رأس القائمة والـ Bottom space كـ Separator (أول خط، وآخر خط، والخط الوحيد، وعناصر المنتصف)
        recyclerView.addItemDecoration(ItemDecoration(mContext, TrashListAdapter.VIEW_TYPE_ITEM))

        // fillBottom يملأ الفراغ تحت آخر عنصر وأثناء الأنيميشن بلون oui_round_and_bgcolor،
        // وزوايا آخر خط لا ترسمها المكتبة هنا لأن آخر عنصر عندها هو الـ Bottom space
        recyclerView.seslSetFillBottomEnabled(true)
        recyclerView.seslSetLastRoundedCorner(false)
        recyclerView.seslSetFastScrollerEnabled(false)
        recyclerView.seslSetGoToTopEnabled(true)
        recyclerView.seslSetSmoothScrollEnabled(true)

        setupRecyclerViewAnimator()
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


    private fun initSelectionManager() {
        val drawerLayout = mDrawerLayout
        val adapter = mAdapter
        val recyclerView = mRecyclerView
        if (drawerLayout == null || adapter == null || recyclerView == null) return

        val selectionManager = TrashSelectionManager(
            requireActivity(),
            drawerLayout,
            adapter,
            recyclerView
        )
        mSelectionManager = selectionManager

        adapter.setSelectionListener(object : TrashListAdapter.OnSelectionListener {
            override fun onStartSelection(adapterPosition: Int) {
                selectionManager.setSelecting(true)
                selectionManager.toggleSelection(adapterPosition)
            }

            override fun onToggleSelection(adapterPosition: Int) {
                selectionManager.toggleSelection(adapterPosition)
            }
        })

        selectionManager.setActionListener(object : TrashSelectionManager.SelectionActionListener {

            override fun onRestoreRequested(fonts: List<FontItem>) {
                handleRestoreAction(fonts)
            }

            override fun onDeletePermanentlyRequested(fonts: List<FontItem>) {
                handleDeletePermanentlyAction(fonts)
            }
        })

        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            selectionManager.onBackPressedCallback
        )
    }


    private fun setupViewModelObservers() {

        mViewModel.getTrashedFontsLiveData().observe(viewLifecycleOwner) { fonts ->
            if (fonts == null) return@observe

            // عند فتح التطبيق من إشعار التقدم بعد حذفه من التطبيقات الأخيرة تُنشأ الواجهة من جديد والعملية ما زالت جارية،
            // فلا نؤجّل أول قائمة، وإلا لا يظهر شيء طوال العملية. نؤجّل ما يصل بعدها فقط
            if (mIsBatchOperationRunning && mHasAppliedTrash) {
                mPendingTrashUpdate = ArrayList(fonts)
                return@observe
            }

            mHasAppliedTrash = true
            val isEmpty = fonts.isEmpty()
            updateEmptyState(isEmpty)
            mAdapter?.submitList(if (isEmpty) null else fonts)

            Log.d(TAG, "Trash list updated: ${fonts.size} items")
        }

        mViewModel.getTrashedFontsCountLiveData().observe(viewLifecycleOwner) { count ->
            if (count != null) {
                mTrashCount = count

                activity?.invalidateOptionsMenu()

                if (mIsBatchOperationRunning) {
                    mPendingTrashCount = count
                    return@observe
                }
                updateSubtitle(count)
            }
        }

        mViewModel.getOperationProgressLiveData().observe(viewLifecycleOwner) { progress ->
            if (progress == null) return@observe

            val progressDialog = mCurrentProgressDialog
            if (progressDialog != null && progressDialog.isShowing) {
                progressDialog.setProgress(progress.current)

            } else if (mIsDialogHidden) {
                updateNotificationForOperation(
                    progress.operationType, progress.current, progress.total)
            }
        }

        mViewModel.getOperationResultLiveData().observe(viewLifecycleOwner) { result ->
            if (result == null) return@observe

            val progressDialog = mCurrentProgressDialog
            if (progressDialog != null && progressDialog.isShowing) {
                progressDialog.dismiss()
            }
            mCurrentProgressDialog = null

            dismissNotificationForOperation(result.operationType)

            mIsDialogHidden = false

            mViewModel.clearOperationResult()

            Log.d(TAG, "Operation complete: ${result.operationType}"
                    + " | succeeded=${result.succeeded}"
                    + " | failed=${result.failed}"
                    + " | cancelled=${result.wasCancelled}")
        }

        BatchOperationState.getIsProcessing().observe(viewLifecycleOwner) { isProcessing ->
            mIsBatchOperationRunning = isProcessing

            activity?.invalidateOptionsMenu()

            val progressDialog = mCurrentProgressDialog
            if (!isProcessing && progressDialog != null && progressDialog.isShowing) {
                progressDialog.dismiss()
                mCurrentProgressDialog = null
            }

            val pendingUpdate = mPendingTrashUpdate
            if (!isProcessing && pendingUpdate != null) {
                val isEmpty = pendingUpdate.isEmpty()
                updateEmptyState(isEmpty)
                mAdapter?.submitList(if (isEmpty) null else pendingUpdate)
                mPendingTrashUpdate = null
            }

            val pendingCount = mPendingTrashCount
            if (!isProcessing && pendingCount != null) {
                updateSubtitle(pendingCount)
                mPendingTrashCount = null
            }
        }

        BatchOperationState.getProgress().observe(viewLifecycleOwner) { progressData ->
            val progressDialog = mCurrentProgressDialog
            if (progressDialog != null && progressDialog.isShowing && progressData != null) {
                progressDialog.setMax(progressData.total)
                progressDialog.setProgress(progressData.current)
            }
        }
    }


    fun handleEmptyTrash() {
        val allFonts = mAdapter?.allFonts ?: return
        if (allFonts.isEmpty()) return

        ActionDialogs.showDeletePermanentlyDialog(
            mContext,
            allFonts.size
        ) { showDeleteProgressAndExecute(allFonts, true) }
    }

    private fun handleRestoreAction(fonts: List<FontItem>) {
        if (fonts.isEmpty()) return

        mSelectionManager?.setSelecting(false)

        showRestoreProgressAndExecute(fonts)
    }

    private fun handleDeletePermanentlyAction(fonts: List<FontItem>) {
        if (fonts.isEmpty()) return

        ActionDialogs.showDeletePermanentlyDialog(
            mContext,
            fonts.size
        ) {
            mSelectionManager?.setSelecting(false)
            showDeleteProgressAndExecute(fonts, false)
        }
    }


    private fun showRestoreProgressAndExecute(fonts: List<FontItem>) {
        mIsDialogHidden = false

        val progressDialog = ActionDialogs.createRestoreProgressDialog(
            mContext,
            fonts.size,

            {
                mViewModel.cancelCurrentOperation()
                mIsDialogHidden = false
                Log.d(TAG, "Restore operation cancelled by user")
            },

            {
                mIsDialogHidden = true
                OperationNotifications.showRestoreNotification(mContext, fonts.size)
                Log.d(TAG, "Restore dialog hidden, notification continues")
            }
        )
        mCurrentProgressDialog = progressDialog

        OperationNotifications.showRestoreNotification(mContext, fonts.size)

        progressDialog.show()

        mViewModel.restoreFonts(fonts)
    }

    private fun showDeleteProgressAndExecute(fonts: List<FontItem>, isEmptyAll: Boolean) {
        mIsDialogHidden = false

        val progressDialog = ActionDialogs.createDeleteProgressDialog(
            mContext,
            fonts.size,

            {
                mViewModel.cancelCurrentOperation()
                mIsDialogHidden = false
                Log.d(TAG, "Delete operation cancelled by user")
            },

            {
                mIsDialogHidden = true
                OperationNotifications.showDeleteNotification(mContext, fonts.size)
                Log.d(TAG, "Delete dialog hidden, notification continues")
            }
        )
        mCurrentProgressDialog = progressDialog

        OperationNotifications.showDeleteNotification(mContext, fonts.size)

        progressDialog.show()

        if (isEmptyAll) {
            mViewModel.emptyTrash()
        } else {
            mViewModel.deletePermanently(fonts)
        }
    }


    private fun updateNotificationForOperation(
        type: OperationType, current: Int, total: Int
    ) {
        when (type) {
            OperationType.RESTORE ->
                OperationNotifications.updateRestoreNotification(mContext, current, total)
            OperationType.DELETE_PERMANENTLY,
            OperationType.EMPTY_TRASH ->
                OperationNotifications.updateDeleteNotification(mContext, current, total)
            OperationType.MOVE_TO_TRASH ->
                OperationNotifications.updateMoveToTrashNotification(mContext, current, total)
        }
    }

    private fun dismissNotificationForOperation(type: OperationType) {
        when (type) {
            OperationType.RESTORE ->
                OperationNotifications.dismissRestoreNotification(mContext)
            OperationType.DELETE_PERMANENTLY,
            OperationType.EMPTY_TRASH ->
                OperationNotifications.dismissDeleteNotification(mContext)
            OperationType.MOVE_TO_TRASH ->
                OperationNotifications.dismissMoveToTrashNotification(mContext)
        }
    }


    fun checkAndReopenProgressDialogPublic() {
        if (isHidden || !isAdded) return

        val isProcessing = BatchOperationState.getIsProcessing().value
        if (isProcessing != true) return

        if (DrawerListItem.TRASH.name != BatchOperationState.getSourceScreen()) return

        if (!BatchOperationState.consumeShouldReopenDialog()) return

        val currentDialog = mCurrentProgressDialog
        if (currentDialog != null && currentDialog.isShowing) return

        reconnectToProgressDialog()
    }

    private fun reconnectToProgressDialog() {
        if (!isAdded) return

        mIsDialogHidden = false

        val lastProgress = BatchOperationState.getProgress().value ?: return

        val progressDialog = ProgressDialog(mContext)
        mCurrentProgressDialog = progressDialog
        progressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL)
        progressDialog.setCancelable(false)

        val localTitle: String = when (lastProgress.operationCode) {
            2 -> resources.getQuantityString(R.plurals.progress_restoring, lastProgress.total)
            3 -> resources.getQuantityString(R.plurals.progress_deleting, lastProgress.total)
            else -> resources.getQuantityString(R.plurals.progress_moving_to_trash, lastProgress.total)
        }

        progressDialog.setTitle(localTitle)
        progressDialog.setMax(lastProgress.total)
        progressDialog.setProgress(lastProgress.current)

        progressDialog.setButton(
            DialogInterface.BUTTON_NEGATIVE,
            getString(android.R.string.cancel)
        ) { dialog, _ ->
            BatchOperationState.requestCancel()
            mViewModel.cancelCurrentOperation()
            dialog.dismiss()
        }

        progressDialog.setButton(
            DialogInterface.BUTTON_POSITIVE,
            getString(R.string.action_hide_dialog)
        ) { dialog, _ ->
            mIsDialogHidden = true
            dialog.dismiss()
        }

        progressDialog.show()
        Log.d(TAG, "reconnectToProgressDialog: progress dialog reopened successfully from global state")
    }


    private fun updateEmptyState(isEmpty: Boolean) {
        mMainContentLayout?.visibility = if (isEmpty) View.GONE else View.VISIBLE

        mUIManager.updateEmptyView(isEmpty)
    }


    private fun updateSubtitle(count: Int) {
        if (mSelectionManager?.isSelecting == true) return

        val hostActivity = activity
        if (hostActivity is MainActivity) {
            hostActivity.updateFontsCount(DrawerListItem.TRASH, count)
        }
    }


    override fun onOffsetChanged(bar: AppBarLayout, offset: Int) {
        mUIManager.updateEmptyViewPosition(offset)
    }


    fun handleBackPressed(): Boolean {
        return mSelectionManager?.handleBackPress() ?: false
    }


    override fun onResume() {
        super.onResume()

        checkAndReopenProgressDialogPublic()

        if (!isHidden) {
            val count = mViewModel.getTrashedFontsCountLiveData().value
            if (count != null) updateSubtitle(count)
        }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)

        setMenuVisibility(!hidden)
        if (!hidden) {
            activity?.invalidateOptionsMenu()
        }

        if (!hidden) {
            checkAndReopenProgressDialogPublic()
            val count = mViewModel.getTrashedFontsCountLiveData().value
            if (count != null) updateSubtitle(count)
        } else {
            // إعادة القائمة إلى الأعلى وهي مخفية، حتى تبدأ من الأعلى فعلياً
            // في المرة القادمة التي تُعرض فيها، دون أي قفزة مرئية
            mUIManager.scrollRecyclerViewToTop()

            val selectionManager = mSelectionManager
            if (selectionManager != null && selectionManager.isSelecting) {
                selectionManager.setSelecting(false)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        mSelectionManager?.refreshActionMode()
    }


    override fun onDestroyView() {
        super.onDestroyView()

        mSelectionManager?.cleanup()
        mSelectionManager = null

        mAppBarLayout?.removeOnOffsetChangedListener(this)
        mAppBarLayout = null

        val progressDialog = mCurrentProgressDialog
        if (progressDialog != null && progressDialog.isShowing) {
            progressDialog.dismiss()
        }
        mCurrentProgressDialog = null

        mPendingTrashUpdate = null
        mPendingTrashCount = null
        mIsBatchOperationRunning = false
        mHasAppliedTrash = false

        mDrawerLayout = null
        mRecyclerView = null
        mAdapter      = null
    }

    override fun onDestroy() {
        super.onDestroy()
        mMainHandler.removeCallbacksAndMessages(null)
    }
}
