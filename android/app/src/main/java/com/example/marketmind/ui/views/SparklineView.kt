package com.example.marketmind.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.example.marketmind.ui.common.MotionHelper

/**
 * Compact sparkline trend curve with glowing area fill for watchlist cards and asset sheets.
 */
class SparklineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var values: List<Float> = emptyList()
    private var accentColor: Int = Color.parseColor("#00F5A0")
    private var revealProgress: Float = 1f
    private var animator: ValueAnimator? = null

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val endDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val linePath = Path()
    private val fillPath = Path()

    fun setSeries(points: List<Float>, lineColor: Int, animate: Boolean = true) {
        values = points
        accentColor = lineColor
        linePaint.color = lineColor
        endDotPaint.color = lineColor

        animator?.cancel()
        if (animate && MotionHelper.animationsEnabled(context)) {
            revealProgress = 0f
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 550
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    revealProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            revealProgress = 1f
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.size < 2 || width <= 0 || height <= 0) return

        val pad = 8f
        val w = width - pad * 2
        val h = height - pad * 2
        val min = values.minOrNull() ?: 0f
        val max = values.maxOrNull() ?: 1f
        val range = (max - min).coerceAtLeast(0.001f)
        val stepX = w / (values.size - 1)

        val visibleCount = ((values.size - 1) * revealProgress).toInt().coerceAtLeast(1)
        val pts = (0..visibleCount).map { i ->
            PointF(pad + i * stepX, pad + h * (1f - (values[i] - min) / range))
        }

        linePath.reset()
        fillPath.reset()
        linePath.moveTo(pts.first().x, pts.first().y)
        fillPath.moveTo(pts.first().x, height - pad)
        fillPath.lineTo(pts.first().x, pts.first().y)

        for (i in 1 until pts.size) {
            val prev = pts[i - 1]
            val curr = pts[i]
            val midX = (prev.x + curr.x) / 2f
            linePath.cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            fillPath.cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
        }

        fillPath.lineTo(pts.last().x, height - pad)
        fillPath.close()

        fillPaint.shader = LinearGradient(
            0f, pad, 0f, height - pad,
            Color.argb(72, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        canvas.drawPath(fillPath, fillPaint)
        canvas.drawPath(linePath, linePaint)
        canvas.drawCircle(pts.last().x, pts.last().y, 6f, endDotPaint)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
    }
}
