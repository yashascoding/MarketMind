package com.example.marketmind.ui.common

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.ProgressBar

/**
 * Shared UI animation and micro-interaction helpers that honor system animator scale.
 */
object MotionHelper {

    fun animationsEnabled(context: Context): Boolean {
        return try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        } catch (_: Exception) {
            true
        }
    }

    fun staggerEntrance(vararg views: View, stepDelayMs: Long = 60L, durationMs: Long = 380L) {
        val list = views.filter { it.visibility == View.VISIBLE }
        if (list.isEmpty()) return
        if (!animationsEnabled(list.first().context)) return

        list.forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = 26f
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(durationMs)
                .setStartDelay(index * stepDelayMs)
                .setInterpolator(DecelerateInterpolator(1.6f))
                .start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun applyPressScale(vararg views: View, pressedScale: Float = 0.97f) {
        views.forEach { target ->
            target.setOnTouchListener { view, event ->
                if (!animationsEnabled(view.context)) return@setOnTouchListener false
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        view.animate().scaleX(pressedScale).scaleY(pressedScale).setDuration(90).start()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                    }
                }
                false
            }
        }
    }

    fun startPulse(view: View, minAlpha: Float = 0.35f, maxScale: Float = 1.25f): Animator? {
        if (!animationsEnabled(view.context)) return null
        val alphaAnim = ObjectAnimator.ofFloat(view, View.ALPHA, 1f, minAlpha).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        val scaleXAnim = ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, maxScale).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        val scaleYAnim = ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, maxScale).apply {
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        return AnimatorSet().apply {
            playTogether(alphaAnim, scaleXAnim, scaleYAnim)
            duration = 1_100
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    fun startShimmerWave(skeletonRoot: View): Animator? {
        if (!animationsEnabled(skeletonRoot.context)) return null
        return ObjectAnimator.ofFloat(skeletonRoot, View.ALPHA, 0.45f, 1f).apply {
            duration = 750
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    fun animateProgressBar(bar: ProgressBar, targetProgress: Int) {
        val clamped = targetProgress.coerceIn(0, bar.max)
        if (!animationsEnabled(bar.context)) {
            bar.progress = clamped
            return
        }
        ObjectAnimator.ofInt(bar, "progress", bar.progress, clamped).apply {
            duration = 650
            interpolator = DecelerateInterpolator(1.4f)
            start()
        }
    }

    fun bounceNavItem(view: View) {
        if (!animationsEnabled(view.context)) return
        view.animate().scaleX(1.08f).scaleY(1.08f).setDuration(130).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }.start()
    }

    fun collectChildren(group: ViewGroup): List<View> =
        (0 until group.childCount).map { group.getChildAt(it) }
}
