package com.oneui.fontviewer.ui.core.base

import android.app.Activity
import android.app.Application
import android.os.Bundle

import java.lang.ref.WeakReference

/**
 * يتتبّع الأنشطة الحية في التطبيق ليتمكن من إعادة بنائها كلها دفعة واحدة عند تغيير الثيم أو الخط أو اللغة.
 * يُسجَّل مرة واحدة من FontViewerApp عبر [register].
 */
object ActivityTracker {

    private val activities = ArrayList<WeakReference<Activity>>()

    @JvmStatic
    fun register(application: Application) {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                activities.add(WeakReference(activity))
            }

            override fun onActivityDestroyed(activity: Activity) {
                for (i in activities.indices.reversed()) {
                    val a = activities[i].get()
                    if (a == null || a === activity) {
                        activities.removeAt(i)
                    }
                }
            }

            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
        })
    }

    /**
     * إعادة بناء جميع الأنشطة الحية
     * تُستخدم عند تغيير الثيم أو الخط أو الإعدادات العامة التي تتطلب
     * إعادة رسم كامل للواجهة
     */
    @JvmStatic
    fun recreateAllActivities() {
        for (ref in ArrayList(activities)) {
            val act = ref.get()
            if (act != null && !act.isFinishing) {
                act.recreate()
            }
        }
    }
}
