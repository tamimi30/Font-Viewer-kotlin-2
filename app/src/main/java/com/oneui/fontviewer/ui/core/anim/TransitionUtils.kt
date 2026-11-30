package com.oneui.fontviewer.ui.core.anim

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import android.widget.FrameLayout

import kotlin.math.roundToInt

object TransitionUtils {

    private const val TAG = "TransitionUtils"

    enum class AnimationType(
        internal val durationMs: Long,
        internal val x1: Float,
        internal val y1: Float,
        internal val x2: Float,
        internal val y2: Float
    ) {

        NONE(0L, 0f, 0f, 1f, 1f),

        FADE(600L, 0.33f, 0f, 0.67f, 1f),

        WIPE_TOP_TO_BOTTOM(600L, 0.33f, 0f, 0.3f, 1f);

        // FADE(600L, 0.22f, 0.25f, 0f, 1f) منحنى One UI.

        internal fun createInterpolator(): PathInterpolator {
            return PathInterpolator(x1, y1, x2, y2)
        }
    }

    // تغيير أنيميشن الثيم
    @JvmField
    val THEME_ANIMATION = AnimationType.FADE

    const val THEME_DURATION_MS = 600L

    // تغيير أنيميشن اللغة
    @JvmField
    val LANGUAGE_ANIMATION = AnimationType.FADE

    const val LANGUAGE_DURATION_MS = 400L


    private const val PENDING_TIMEOUT_MS = 3000L

    private var pendingSnapshot: Bitmap? = null
    private var pendingAnimation: AnimationType? = null
    private var pendingDurationMs = 0L
    private var ownerActivityName: String? = null
    private var oldNightFlag = 0
    private var oldLanguage: String? = null
    private var captureTime = 0L

    @JvmStatic
    fun prepareForThemeChange(activity: Activity?) {
        capture(activity, THEME_ANIMATION, THEME_DURATION_MS)
    }

    @JvmStatic
    fun prepareForLanguageChange(activity: Activity?) {
        capture(activity, LANGUAGE_ANIMATION, LANGUAGE_DURATION_MS)
    }

    private fun capture(activity: Activity?, animation: AnimationType, durationMs: Long) {
        discardPending()

        if (activity == null || animation == AnimationType.NONE) {
            return
        }

        val decor = activity.window.decorView
        val width = decor.width
        val height = decor.height
        if (width <= 0 || height <= 0) {
            return
        }

        try {
            finishTouchEffects(decor)

            val snapshot = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(snapshot))

            pendingSnapshot = snapshot
            pendingAnimation = animation
            pendingDurationMs = durationMs
            ownerActivityName = activity.javaClass.name
            oldNightFlag = getNightFlag(activity)
            oldLanguage = getLanguage(activity)
            captureTime = SystemClock.elapsedRealtime()

            Handler(Looper.getMainLooper()).postDelayed({
                if (pendingSnapshot === snapshot) {
                    discardPending()
                }
            }, PENDING_TIMEOUT_MS)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Failed to capture snapshot", e)
            discardPending()
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "Failed to capture snapshot", e)
            discardPending()
        }
    }

    @JvmStatic
    fun playIfPending(activity: Activity?) {
        val snapshot = pendingSnapshot
        if (snapshot == null || activity == null) {
            return
        }

        if (activity.javaClass.name != ownerActivityName) {
            return
        }

        val type = pendingAnimation ?: AnimationType.NONE
        val durationMs = pendingDurationMs
        val previousNightFlag = oldNightFlag
        val previousLanguage = oldLanguage
        val expired = SystemClock.elapsedRealtime() - captureTime > PENDING_TIMEOUT_MS
        clearPending()

        val changed = getNightFlag(activity) != previousNightFlag
                || getLanguage(activity) != previousLanguage

        if (expired || !changed || type == AnimationType.NONE || activity.isFinishing) {
            snapshot.recycle()
            return
        }

        val decor = activity.window.decorView as ViewGroup
        val overlay = SnapshotOverlayView(activity, snapshot, type, durationMs)
        decor.addView(
            overlay, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        overlay.start()
    }

    /**
     * يعرض صورة اللقطة المنتظرة ثابتة (بدون أنيميشن) فوق الشاشة الحالية، ولا يستهلكها: تبقى
     * منتظرة لتُعرض بالأنيميشن في الشاشة الجديدة بعد إعادة البناء (playIfPending).
     * الطبقة تُزال تلقائياً عندما يعيد النظام بناء الشاشة.
     */
    @JvmStatic
    fun freezeScreen(activity: Activity?) {
        val snapshot = pendingSnapshot
        val animation = pendingAnimation
        if (snapshot == null || animation == null || activity == null
            || activity.javaClass.name != ownerActivityName
            || SystemClock.elapsedRealtime() - captureTime > PENDING_TIMEOUT_MS
        ) {
            return
        }

        val decor = activity.window.decorView as ViewGroup
        decor.addView(
            SnapshotOverlayView(activity, snapshot, animation, pendingDurationMs),
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    /**
     * ★ تغيير جزء من الواجهة بأنيميشن، داخل نفس الشاشة (بدون إعادة بناء) ★
     *
     * للتغيير المتزامن (يحدث فوراً داخل Runnable):
     *
     *     TransitionUtils.run(recyclerView, TransitionUtils.AnimationType.FADE) {
     *         adapter.submitList(newList)
     *     }
     *
     * @param target    الجزء الذي سيتغير (قائمة، حاوية، أو decorView للشاشة كاملة)
     * @param animation نوع الأنيميشن
     * @param change    الكود الذي يغيّر الواجهة
     */
    @JvmStatic
    fun run(target: View?, animation: AnimationType, change: Runnable) {
        val handle = begin(target, animation)
        change.run()
        handle.play()
    }

    /**
     * ★ نفس الفكرة للتغيير غير المتزامن (مثل تحميل بيانات) على مرحلتين ★
     *
     *     // 1) قبل بدء التغيير: نلتقط صورة للشكل القديم (الشاشة تبقى حيّة ومتفاعلة)
     *     transition = TransitionUtils.begin(container, TransitionUtils.AnimationType.FADE)
     *
     *     // 2) عندما تصبح الواجهة الجديدة جاهزة (بعد تحديث الواجهة مباشرة): نشغّل الأنيميشن
     *     transition.play()
     *
     * إذا فشلت العملية أو أُلغيت نستدعي cancel() (أو نترك الكائن، فلا يتسرب شيء).
     */
    @JvmStatic
    fun begin(target: View?, animation: AnimationType): Handle {
        return Handle(target, animation)
    }

    class Handle internal constructor(
        private val target: View?,
        private val animation: AnimationType
    ) {

        private val location = IntArray(2)
        private var snapshot: Bitmap? = null

        init {
            if (target != null && animation != AnimationType.NONE
                && target.width > 0 && target.height > 0
            ) {
                try {
                    finishTouchEffects(target)
                    target.getLocationInWindow(location)

                    val bitmap = Bitmap.createBitmap(
                        target.width, target.height, Bitmap.Config.ARGB_8888
                    )
                    target.draw(Canvas(bitmap))
                    snapshot = bitmap
                } catch (e: RuntimeException) {
                    Log.e(TAG, "Failed to capture snapshot", e)
                } catch (e: OutOfMemoryError) {
                    Log.e(TAG, "Failed to capture snapshot", e)
                }
            }
        }

        /** يعرض صورة الشكل القديم فوق مكانها ويحرّكها لتظهر الواجهة الجديدة (مرة واحدة فقط). */
        @SuppressLint("RtlHardcoded")
        fun play() {
            val bitmap = snapshot
            snapshot = null

            if (bitmap == null || target == null || !target.isAttachedToWindow
                || target.rootView !is FrameLayout
            ) {
                return
            }

            // Gravity.LEFT (مطلق) وليس START: حتى يكون المكان صحيحاً في الواجهات RTL أيضاً
            val params = FrameLayout.LayoutParams(
                bitmap.width, bitmap.height, Gravity.TOP or Gravity.LEFT
            )
            params.leftMargin = location[0]
            params.topMargin = location[1]

            val overlay =
                SnapshotOverlayView(target.context, bitmap, animation, animation.durationMs)
            (target.rootView as FrameLayout).addView(overlay, params)
            overlay.start()
        }

        /** يتخلى عن اللقطة دون تشغيل أي أنيميشن. */
        fun cancel() {
            snapshot = null
        }
    }

    private fun finishTouchEffects(view: View) {
        view.jumpDrawablesToCurrentState()

        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                finishTouchEffects(view.getChildAt(i))
            }
        }
    }

    // الوسم الكامل (مثل ar أو ar-MA) وليس رمز اللغة فقط، حتى يُعدّ التبديل بين ar و ar-MA تغييراً
    // فيُشغَّل الأنيميشن
    private fun getLanguage(context: Context): String {
        return context.resources.configuration.locales[0].toLanguageTag()
    }

    private fun getNightFlag(context: Context): Int {
        return context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    }

    private fun clearPending() {
        pendingSnapshot = null
        pendingAnimation = null
        pendingDurationMs = 0L
        ownerActivityName = null
    }

    private fun discardPending() {
        val snapshot = pendingSnapshot
        clearPending()
        snapshot?.recycle()
    }

    private class SnapshotOverlayView(
        context: Context,
        private var snapshot: Bitmap?,
        private val type: AnimationType,
        private val durationMs: Long
    ) : View(context) {

        private val dst = Rect()
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        private var progress = 0f
        private var released = false

        init {
            setWillNotDraw(false)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            z = 1000f
        }

        fun start() {
            val animator = ValueAnimator.ofFloat(0f, 1f)
            animator.duration = durationMs
            animator.interpolator = type.createInterpolator()
            animator.addUpdateListener { a ->
                progress = a.animatedValue as Float
                invalidate()
            }
            animator.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    release()
                }
            })

            addOnAttachStateChangeListener(object : OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}

                override fun onViewDetachedFromWindow(v: View) {
                    released = true
                    snapshot = null
                    animator.cancel()
                }
            })

            viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    viewTreeObserver.removeOnPreDrawListener(this)
                    if (!released) {
                        animator.start()
                    }
                    return true
                }
            })
        }

        private fun release() {
            if (released) {
                return
            }
            released = true

            (parent as? ViewGroup)?.removeView(this)
            snapshot = null
        }

        override fun onDraw(canvas: Canvas) {
            val bitmap = snapshot ?: return

            val width = width
            val height = height
            dst.set(0, 0, width, height)

            when (type) {
                AnimationType.FADE -> {
                    paint.alpha = (255f * (1f - progress)).roundToInt()
                    canvas.drawBitmap(bitmap, null, dst, paint)
                }

                AnimationType.WIPE_TOP_TO_BOTTOM -> {
                    paint.alpha = 255
                    canvas.save()
                    canvas.clipRect(0f, height * progress, width.toFloat(), height.toFloat())
                    canvas.drawBitmap(bitmap, null, dst, paint)
                    canvas.restore()
                }

                AnimationType.NONE -> {}
            }
        }
    }
}
