package com.example.marketmind.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.example.marketmind.R
import com.example.marketmind.ui.common.MotionHelper
import java.util.Locale

data class ModelBarItem(
    val label: String,
    val score: Float,
    val color: Int,
    val formattedValue: String
)

/**
 * Animated horizontal neon comparison bar chart for comparing ML models in AI Model Lab.
 */
class ModelComparisonChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var items: List<ModelBarItem> = emptyList()
    private var maxScore: Float = 1f
    private var progress: Float = 1f
    private var animator: ValueAnimator? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.surface_elevated_dark)
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary_dark)
        textSize = 34f
        isFakeBoldText = true
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_cyan)
        textSize = 34f
        isFakeBoldText = true
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.MONOSPACE
    }
    private val rect = RectF()

    fun setBars(newItems: List<ModelBarItem>, scaleMax: Float = 1f, animate: Boolean = true) {
        items = newItems
        maxScore = scaleMax.coerceAtLeast(0.01f)
        animator?.cancel()
        if (animate && MotionHelper.animationsEnabled(context)) {
            progress = 0f
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 650
                interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            progress = 1f
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty() || width <= 0 || height <= 0) return

        val padH = 12f
        val rowH = height.toFloat() / items.size
        val barHeight = 24f

        items.forEachIndexed { index, item ->
            val top = index * rowH + 14f
            canvas.drawText(item.label, padH, top + 28f, labelPaint)
            valuePaint.color = item.color
            canvas.drawText(item.formattedValue, width - padH, top + 28f, valuePaint)

            val barTop = top + 44f
            val barWidth = (width - padH * 2).coerceAtLeast(10f)
            rect.set(padH, barTop, padH + barWidth, barTop + barHeight)
            canvas.drawRoundRect(rect, barHeight / 2f, barHeight / 2f, trackPaint)

            val fraction = (item.score / maxScore).coerceIn(0.02f, 1f) * progress
            val activeEnd = padH + barWidth * fraction
            barPaint.shader = LinearGradient(
                padH, barTop, activeEnd, barTop,
                Color.argb(180, Color.red(item.color), Color.green(item.color), Color.blue(item.color)),
                item.color,
                Shader.TileMode.CLAMP
            )
            rect.set(padH, barTop, activeEnd, barTop + barHeight)
            canvas.drawRoundRect(rect, barHeight / 2f, barHeight / 2f, barPaint)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
    }
}
