package com.example.marketmind.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindTheme
import kotlin.math.cos
import kotlin.math.sin

private const val MESH_SHADER_SRC = """
uniform float2 uResolution;
uniform float uTime;
uniform float4 uBase;
uniform float4 uOrb1;
uniform float4 uOrb2;
uniform float4 uOrb3;
uniform float uStrength;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float2 p1 = float2(0.82 + 0.10 * sin(uTime * 0.7), 0.14 + 0.08 * cos(uTime * 0.5));
    float2 p2 = float2(0.16 + 0.11 * cos(uTime * 0.45), 0.52 + 0.12 * sin(uTime * 0.6));
    float2 p3 = float2(0.62 + 0.12 * sin(uTime * 0.35 + 1.4), 0.88 + 0.07 * cos(uTime * 0.55));

    float d1 = exp(-dot(uv - p1, uv - p1) * 4.2);
    float d2 = exp(-dot(uv - p2, uv - p2) * 3.8);
    float d3 = exp(-dot(uv - p3, uv - p3) * 3.6);

    float4 col = uBase;
    col = mix(col, uOrb1, clamp(d1 * uStrength, 0.0, 0.75));
    col = mix(col, uOrb2, clamp(d2 * uStrength * 0.85, 0.0, 0.70));
    col = mix(col, uOrb3, clamp(d3 * uStrength * 0.75, 0.0, 0.65));
    return half4(col);
}
"""

/**
 * Ambient regime-reactive mesh gradient canvas. Uses AGSL RuntimeShader on Android 13+
 * and silky radial orb gradients on API 24-32, freezing cleanly under reduced motion.
 */
@Composable
fun RegimeMeshBackground(
    modifier: Modifier = Modifier
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current

    val phase = if (reducedMotion) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "meshDrift")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 22_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "meshPhase"
        )
        anim
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslMeshCanvas(
            modifier = modifier.fillMaxSize(),
            phase = phase,
            base = palette.background,
            orb1 = palette.meshOrbPrimary,
            orb2 = palette.meshOrbSecondary,
            orb3 = palette.meshOrbTertiary,
            strength = if (palette.isDark) 0.52f else 0.44f
        )
    } else {
        FallbackOrbCanvas(
            modifier = modifier
                .fillMaxSize()
                .background(palette.background),
            phase = phase,
            orb1 = palette.meshOrbPrimary,
            orb2 = palette.meshOrbSecondary,
            orb3 = palette.meshOrbTertiary,
            alphaScale = if (palette.isDark) 0.36f else 0.30f
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslMeshCanvas(
    modifier: Modifier,
    phase: Float,
    base: Color,
    orb1: Color,
    orb2: Color,
    orb3: Color,
    strength: Float
) {
    val shader = remember { RuntimeShader(MESH_SHADER_SRC) }
    val brush = remember(shader) { ShaderBrush(shader) }
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            shader.setFloatUniform("uResolution", size.width, size.height)
            shader.setFloatUniform("uTime", phase)
            shader.setFloatUniform("uBase", base.red, base.green, base.blue, 1f)
            shader.setFloatUniform("uOrb1", orb1.red, orb1.green, orb1.blue, 1f)
            shader.setFloatUniform("uOrb2", orb2.red, orb2.green, orb2.blue, 1f)
            shader.setFloatUniform("uOrb3", orb3.red, orb3.green, orb3.blue, 1f)
            shader.setFloatUniform("uStrength", strength)
            drawRect(brush = brush)
        }
    }
}

@Composable
private fun FallbackOrbCanvas(
    modifier: Modifier,
    phase: Float,
    orb1: Color,
    orb2: Color,
    orb3: Color,
    alphaScale: Float
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val c1 = Offset(w * (0.82f + 0.08f * sin(phase)), h * (0.16f + 0.06f * cos(phase)))
        val c2 = Offset(w * (0.16f + 0.09f * cos(phase)), h * (0.52f + 0.08f * sin(phase)))
        val c3 = Offset(w * (0.60f + 0.08f * sin(phase + 1.2f)), h * (0.86f + 0.05f * cos(phase)))

        val r1 = w.coerceAtLeast(h) * 0.65f
        val r2 = w.coerceAtLeast(h) * 0.62f
        val r3 = w.coerceAtLeast(h) * 0.58f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(orb1.copy(alpha = alphaScale), Color.Transparent),
                center = c1,
                radius = r1
            ),
            radius = r1,
            center = c1
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(orb2.copy(alpha = alphaScale * 0.85f), Color.Transparent),
                center = c2,
                radius = r2
            ),
            radius = r2,
            center = c2
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(orb3.copy(alpha = alphaScale * 0.75f), Color.Transparent),
                center = c3,
                radius = r3
            ),
            radius = r3,
            center = c3
        )
    }
}
