package com.oneui.fontviewer.service

import android.util.Log

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData

import java.util.concurrent.atomic.AtomicBoolean

object BatchOperationState {

    private const val TAG = "BatchOperationState"

    private val _isProcessing = MutableLiveData(false)

    // اسم الشاشة المصدر للعملية (مفتاح نصي محايد). تضبطه الواجهة وتقرأه الخدمة/الإشعار دون معرفة أي نوع من الواجهة
    @Volatile
    private var _sourceScreen: String? = null

    class ProgressData @JvmOverloads constructor(
        @JvmField val current: Int,
        @JvmField val total: Int,
        @JvmField val title: String?,
        @JvmField val operationCode: Int = 1
    )

    private val _progress = MutableLiveData<ProgressData>()

    @Volatile
    private var _currentCancelFlag: AtomicBoolean? = null

    @Volatile
    private var _shouldReopenDialog = false

    @JvmStatic
    fun setShouldReopenDialog(shouldReopen: Boolean) {
        _shouldReopenDialog = shouldReopen
    }

    @JvmStatic
    fun consumeShouldReopenDialog(): Boolean {
        val value = _shouldReopenDialog
        _shouldReopenDialog = false
        return value
    }


    @JvmStatic
    fun getIsProcessing(): LiveData<Boolean> {
        return _isProcessing
    }

    @JvmStatic
    fun getProgress(): LiveData<ProgressData> {
        return _progress
    }

    @JvmStatic
    fun getSourceScreen(): String? {
        return _sourceScreen
    }

    @JvmStatic
    fun setProcessing(isProcessing: Boolean) {
        if (!isProcessing) {
            _sourceScreen = null
        }
        _isProcessing.postValue(isProcessing)
    }

    @JvmStatic
    fun setSourceScreen(screenName: String?) {
        _sourceScreen = screenName
        Log.d(TAG, "setSourceScreen=$screenName")
    }

    @JvmStatic
    @JvmOverloads
    fun updateProgress(current: Int, total: Int, title: String?, operationCode: Int = 1) {
        _progress.postValue(ProgressData(current, total, title, operationCode))
    }


    @JvmStatic
    fun setCancelFlag(flag: AtomicBoolean?) {
        _currentCancelFlag = flag
        Log.d(TAG, "Cancel flag registered for current operation")
    }

    @JvmStatic
    fun requestCancel() {
        val flag = _currentCancelFlag
        if (flag != null) {
            flag.set(true)
            Log.d(TAG, "Cancel requested via notification — flag set to true")
        } else {
            Log.w(TAG, "requestCancel() called but no cancel flag is registered")
        }
    }
}
