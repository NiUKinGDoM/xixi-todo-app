package com.xixi.todo.nativeapp.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.hoomanmmd.fadeoutparticle.core.Constants
import com.github.hoomanmmd.fadeoutparticle.core.Particle
import com.github.hoomanmmd.fadeoutparticle.core.generateParticles
import com.github.hoomanmmd.fadeoutparticle.core.interpolateYAxis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/** 消散语义：删除=半透明红粒子，完成=半透明绿粒子 */
enum class VanishKind { DELETE, COMPLETE }

/**
 * 与 FadeOutParticle 2.0.6 完全同源的绘制层与运动曲线（擦除、网格采样、粒子飘散、
 * 缓动、时长一字不改），仅把粒子颜色替换为传入的半透明语义色：
 * 删除=半透明红，完成=半透明绿。库本身颜色写死为位图采样，无法从外部改，故在此沿用其
 * 公开 core API 做最小着色适配。
 */
@Stable
class TintedFadeOutState(val kind: VanishKind) {
    internal val progress = Animatable(0f)
    internal var particles by mutableStateOf<List<Particle>>(emptyList())
    internal var animationRequest by mutableStateOf<AnimationRequest?>(null)
        private set
    val isRunning: Boolean get() = progress.isRunning

    fun start(durationMillis: Int = 700) {
        if (isRunning) return
        animationRequest = AnimationRequest(tween(durationMillis, easing = TintedDecelerate))
    }

    fun reset() {
        animationRequest = null
    }

    internal suspend fun restore() {
        progress.snapTo(0f)
        particles = emptyList()
    }
}

internal class AnimationRequest(val spec: AnimationSpec<Float>)
private val TintedDecelerate = Easing { 1f - (1f - it) * (1f - it) }

@Composable
fun Modifier.fadeOutTinted(
    state: TintedFadeOutState,
    tint: Color,
    applyPadding: Boolean = false
): Modifier {
    val layer = rememberGraphicsLayer()
    val density by rememberUpdatedState(LocalDensity.current)
    val liveTint by rememberUpdatedState(tint)
    androidx.compose.runtime.LaunchedEffect(state, layer) {
        snapshotFlow { state.animationRequest }
            .distinctUntilChanged()
            .collectLatest { req ->
                if (req != null) state.playTinted(layer, req.spec, { density }, liveTint)
                else state.restore()
            }
    }
    val modifier = this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
            val progress = state.progress.value
            if (progress == 0f) return@drawWithContent
            val width = size.width
            val limited = minOf(width, Constants.LIMIT_WIDTH_DP.dp.toPx())
            val leftToRight = state.kind == VanishKind.COMPLETE
            val edge = if (leftToRight) progress * (width + limited)
                       else width - progress * (width + limited)
            val band = 8.dp.toPx()
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to if (leftToRight) Color.Transparent else Color.White,
                    1f to if (leftToRight) Color.White else Color.Transparent,
                    startX = if (leftToRight) edge - band else edge,
                    endX = if (leftToRight) edge else edge + band
                ),
                blendMode = BlendMode.DstIn
            )
            drawTintedParticles(state.particles, edge, limited, leftToRight)
        }
    return if (applyPadding) modifier.padding(8.dp) else modifier
}

private fun DrawScope.drawTintedParticles(
    particles: List<Particle>,
    limit: Float,
    limitedWidth: Float,
    leftToRight: Boolean
) {
    if (particles.isEmpty()) return
    val xCoefficient = Constants.X_COEFFICIENT.dp.toPx()
    val yCoefficient = Constants.Y_COEFFICIENT.dp.toPx()
    for (particle in particles) {
        // 完成：左端先碎、粒子向右飘；删除：右端先碎、粒子向左飘
        if (leftToRight && particle.cx >= limit) continue
        if (!leftToRight && particle.cx <= limit) continue
        val progress = (if (leftToRight) (limit - particle.cx) else (particle.cx - limit)) /
            limitedWidth
        val p = progress.coerceAtMost(1f)
        drawCircle(
            color = Color(particle.color),
            radius = particle.radius,
            alpha = 1f - p,
            center = Offset(
                x = particle.cx + (if (leftToRight) 1f else -1f) * p * xCoefficient * particle.xFactor,
                y = particle.cy + p.interpolateYAxis(particle.pathType) * yCoefficient * particle.yFactor
            )
        )
    }
}

private suspend fun TintedFadeOutState.playTinted(
    layer: GraphicsLayer,
    spec: AnimationSpec<Float>,
    density: () -> Density,
    tint: Color
) {
    while (layer.size.width <= 0 || layer.size.height <= 0) {
        withFrameNanos { }
    }
    val androidBitmap = layer.toImageBitmap().asAndroidBitmap()
    val copied = androidBitmap.config == Bitmap.Config.HARDWARE
    val bitmap = if (copied) androidBitmap.copy(Bitmap.Config.ARGB_8888, false) else androidBitmap
    val width = layer.size.width
    val height = layer.size.height
    val d = density().density
    // 与库一致生成粒子网格，仅把采样色替换为半透明红/绿，保留按半径的透明度差异
    val sampled = withContext(Dispatchers.Default) {
        bitmap.generateParticles(width.toFloat(), height.toFloat(), d, 1f)
    }
    if (copied) bitmap.recycle()
    particles = sampled.map { p ->
        val a = (((p.color ushr 24) and 0xFF) * 0.85f).toInt()
        Particle(
            cx = p.cx, cy = p.cy, radius = p.radius,
            color = android.graphics.Color.argb(
                a, (tint.red * 255).toInt(), (tint.green * 255).toInt(), (tint.blue * 255).toInt()
            ),
            pathType = p.pathType, xFactor = p.xFactor, yFactor = p.yFactor
        )
    }
    progress.animateTo(1f, spec)
}
