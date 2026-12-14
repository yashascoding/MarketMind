package com.example.marketmind.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.example.marketmind.R
import com.example.marketmind.ui.common.MotionHelper
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

class RiskGaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var riskProbability: Float = 0f
    private var animatedProbability: Float = 0f
    private var riskThreshold: Float = 43.5f
    private var isDataLoaded: Boolean = false
    private var pulsePhase: Float = 0.5f

    private val arcBounds = RectF()
    private val badgeRect = RectF()
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val thresholdTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FF416C")
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val lowColor = ContextCompat.getColor(context, R.color.risk_low)
    private val moderateColor = ContextCompat.getColor(context, R.color.risk_moderate)
    private val highColor = ContextCompat.getColor(context, R.color.risk_high)
    private val criticalColor = ContextCompat.getColor(context, R.color.risk_critical)
    private val trackColor = ContextCompat.getColor(context, R.color.stroke_dark)
    private val textPrimaryColor = ContextCompat.getColor(context, R.color.text_primary_dark)
    private val textSecondaryColor = ContextCompat.getColor(context, R.color.text_secondary_dark)

    private var animator: ValueAnimator? = null
    private var pulseAnimator: ValueAnimator? = null

    fun setRiskProbability(probability: Float?, animate: Boolean = true, threshold: Float = 43.5f) {
        if (probability == null) {
            isDataLoaded = false
            pulseAnimator?.cancel()
            invalidate()
            return
        }
        val target = probability.coerceIn(0f, 100f)
        riskThreshold = threshold.coerceIn(5f, 95f)
        isDataLoaded = true
        riskProbability = target

        animator?.cancel()
        if (animate && MotionHelper.animationsEnabled(context)) {
            animator = ValueAnimator.ofFloat(animatedProbability, target).apply {
                duration = 950
                interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener { anim ->
                    animatedProbability = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
            ensurePulseRunning()
        } else {
            animatedProbability = target
            invalidate()
        }
    }

    private fun ensurePulseRunning() {
        if (pulseAnimator?.isRunning == true || !MotionHelper.animationsEnabled(context)) return
        pulseAnimator = ValueAnimator.ofFloat(0.25f, 1f).apply {
            duration = 1_500
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                pulsePhase = it.animatedValue as Float
                if (isDataLoaded) invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        val strokeWidth = w * 0.085f
        val padding = strokeWidth / 2f + 16f
        arcBounds.set(padding, padding, w - padding, h * 1.55f - padding)

        val cx = w / 2f
        val cy = (arcBounds.top + arcBounds.bottom) / 2f
        val radius = arcBounds.width() / 2f

        // Background track arc
        strokePaint.shader = null
        strokePaint.color = trackColor
        strokePaint.strokeWidth = strokeWidth
        canvas.drawArc(arcBounds, 180f, 180f, false, strokePaint)

        // Subtle quadrant ticks
        tickPaint.color = textSecondaryColor
        for (i in 0..4) {
            drawTick(canvas, cx, cy, radius, strokeWidth, i * 25f, tickPaint, 4f)
        }

        if (!isDataLoaded) {
            textPaint.color = textSecondaryColor
            textPaint.textSize = w * 0.075f
            canvas.drawText(context.getString(R.string.risk_no_data), cx, h * 0.55f, textPaint)
            return
        }

        val currentColor = when {
            animatedProbability < 25f -> lowColor
            animatedProbability < 50f -> moderateColor
            animatedProbability < 75f -> highColor
            else -> criticalColor
        }

        // Ambient radial center halo matching current risk severity
        val haloRadius = radius * 0.72f
        val haloAlpha = (24 + pulsePhase * 30).toInt()
        glowPaint.shader = RadialGradient(
            cx, h * 0.62f, haloRadius,
            Color.argb(haloAlpha, Color.red(currentColor), Color.green(currentColor), Color.blue(currentColor)),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, h * 0.62f, haloRadius, glowPaint)

        // Gradient sweep filled arc across risk spectrum
        val sweepMatrix = Matrix().apply { postRotate(180f, cx, cy) }
        val spectrum = SweepGradient(
            cx, cy,
            intArrayOf(lowColor, moderateColor, highColor, criticalColor, criticalColor),
            floatArrayOf(0f, 0.22f, 0.38f, 0.50f, 1f)
        )
        spectrum.setLocalMatrix(sweepMatrix)
        strokePaint.shader = spectrum
        val currentSweep = (animatedProbability / 100f) * 180f
        if (currentSweep > 0.5f) {
            canvas.drawArc(arcBounds, 180f, currentSweep, false, strokePaint)
        }
        strokePaint.shader = null

        // Model threshold tick marker
        drawTick(canvas, cx, cy, radius, strokeWidth, riskThreshold, thresholdTickPaint, 8f)

        // Glowing tip circle + pulse ring
        val pointerAngleRad = Math.toRadians(180.0 + (animatedProbability / 100f) * 180.0)
        val px = (cx + radius * cos(pointerAngleRad)).toFloat()
        val py = (cy + radius * sin(pointerAngleRad)).toFloat()

        pointerPaint.color = adjustAlpha(currentColor, 0.22f + pulsePhase * 0.28f)
        canvas.drawCircle(px, py, strokeWidth * (0.62f + pulsePhase * 0.16f), pointerPaint)
        pointerPaint.color = Color.WHITE
        canvas.drawCircle(px, py, strokeWidth * 0.44f, pointerPaint)
        pointerPaint.color = currentColor
        canvas.drawCircle(px, py, strokeWidth * 0.29f, pointerPaint)

        // Numeric Percentage
        textPaint.color = textPrimaryColor
        textPaint.textSize = w * 0.16f
        canvas.drawText(String.format(Locale.US, "%.1f%%", animatedProbability), cx, h * 0.52f, textPaint)

        // Category Pill
        val categoryLabel = when {
            animatedProbability < 25f -> context.getString(R.string.risk_level_low)
            animatedProbability < 50f -> context.getString(R.string.risk_level_moderate)
            animatedProbability < 75f -> context.getString(R.string.risk_level_high)
            else -> context.getString(R.string.risk_level_critical)
        }
        labelPaint.color = currentColor
        labelPaint.textSize = w * 0.062f

        val textWidth = labelPaint.measureText(categoryLabel)
        val badgeHeight = w * 0.09f
        val badgeTop = h * 0.62f
        badgeRect.set(
            cx - textWidth / 2f - 24f,
            badgeTop,
            cx + textWidth / 2f + 24f,
            badgeTop + badgeHeight
        )
        badgeBgPaint.color = adjustAlpha(currentColor, 0.18f)
        canvas.drawRoundRect(badgeRect, badgeHeight / 2f, badgeHeight / 2f, badgeBgPaint)
        canvas.drawText(categoryLabel, cx, badgeTop + badgeHeight * 0.72f, labelPaint)
    }

    private fun drawTick(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        strokeWidth: Float,
        pct: Float,
        paint: Paint,
        extraOut: Float
    ) {
        val angleRad = Math.toRadians(180.0 + (pct / 100f) * 180.0)
        val x1 = (cx + (radius - strokeWidth / 2f - extraOut) * cos(angleRad)).toFloat()
        val y1 = (cy + (radius - strokeWidth / 2f - extraOut) * sin(angleRad)).toFloat()
        val x2 = (cx + (radius + strokeWidth / 2f + extraOut) * cos(angleRad)).toFloat()
        val y2 = (cy + (radius + strokeWidth / 2f + extraOut) * sin(angleRad)).toFloat()
        canvas.drawLine(x1, y1, x2, y2, paint)
    }

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = Math.round(Color.alpha(color) * factor)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
        pulseAnimator?.cancel()
    }
}
