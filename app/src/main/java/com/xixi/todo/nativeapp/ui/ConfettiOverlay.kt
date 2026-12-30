package com.xixi.todo.nativeapp.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.random.Random

private data class ConfettiPiece(
    val vx: Float, val vy: Float, val life: Float,
    val rot: Float, val size: Float, val color: Color,
    val origin: Int, val round: Boolean
)

/**
 * 完成待办时的礼花喝彩（2026-12-30）：
 * · 分项/普通任务：48 片、1.1 秒
 * · 大项完成（big=true）：120 片、1.6 秒，底部中央 + 左右两侧三处同时喷发，更夸张
 * 绘制期读 Animatable 零重组，不拦截任何点击。
 */
@Composable
fun ConfettiOverlay(
    trigger: Long,
    big: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(1f) }
    LaunchedEffect(trigger) {
        if (trigger == 0L) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(if (big) 1600 else 1100, easing = LinearEasing))
    }
    val pieces = remember(big, dark) { makePieces(big, dark) }
    Canvas(modifier) {
        val p = progress.value
        if (p <= 0f || p >= 1f) return@Canvas
        pieces.forEach { c ->
            val t = p / c.life
            if (t > 1f) return@forEach
            val originX = when (c.origin) {
                1 -> size.width * 0.08f
                2 -> size.width * 0.92f
                else -> size.width * 0.5f
            }
            val originY = if (c.origin == 0) size.height * 0.88f else size.height * 0.93f
            val x = originX + c.vx * t * size.width
            val y = originY + (c.vy * t + 0.52f * t * t) * size.height
            val alpha = (1f - t * t).coerceIn(0f, 1f)
            val s = c.size.dp.toPx()
            rotate(degrees = c.rot * t, pivot = Offset(x, y)) {
                if (c.round) {
                    drawCircle(color = c.color.copy(alpha = alpha), radius = s / 2f, center = Offset(x, y))
                } else {
                    drawRoundRect(
                        color = c.color.copy(alpha = alpha),
                        topLeft = Offset(x - s / 2f, y - s / 2f),
                        size = Size(s * 0.62f, s),
                        cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                    )
                }
            }
        }
    }
}

private fun makePieces(big: Boolean, dark: Boolean): List<ConfettiPiece> {
    val palette = listOf(
        if (dark) Color(0xFFA5B4FC) else Color(0xFF4F46E5),
        Color(0xFFF5B942),
        Color(0xFF35C08A),
        Color(0xFFF472B6),
        Color(0xFFFB923C),
        Color(0xFF38BDF8),
        Color(0xFFEF4444)
    )
    val rnd = Random(if (big) 20261231 else 20261230)
    val count = if (big) 120 else 48
    return (0 until count).map { i ->
        val origin = if (!big) 0 else when (i % 3) {
            0 -> 0
            1 -> 1
            else -> 2
        }
        val spread = if (big) 1.45f else 1.15f
        val lift = if (big) 0.32f else 0.22f
        ConfettiPiece(
            vx = (rnd.nextFloat() - 0.5f) * spread + when (origin) {
                1 -> 0.35f; 2 -> -0.35f; else -> 0f
            },
            vy = -(lift + rnd.nextFloat() * (if (big) 0.55f else 0.38f)),
            life = if (big) 0.82f + rnd.nextFloat() * 0.18f else 0.78f + rnd.nextFloat() * 0.22f,
            rot = (if (rnd.nextBoolean()) 1f else -1f) * (360f + rnd.nextFloat() * 600f),
            size = (if (big) 10f else 8f) + rnd.nextFloat() * (if (big) 10f else 7f),
            color = palette[i % palette.size],
            origin = origin,
            round = rnd.nextFloat() < 0.22f
        )
    }
}
