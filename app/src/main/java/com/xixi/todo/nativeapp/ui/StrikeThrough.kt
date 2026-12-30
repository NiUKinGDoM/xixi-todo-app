package com.xixi.todo.nativeapp.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 完成时的划掉动画（2026-12-30）：
 * 删除线从标题左端平滑画到右端，进度在绘制期读取，零重组；
 * 取消完成时反向收回。
 */
@Composable
fun Modifier.strikeThrough(enabled: Boolean, color: Color? = null): Modifier {
    val progress = remember { Animatable(if (enabled) 1f else 0f) }
    LaunchedEffect(enabled) {
        progress.animateTo(if (enabled) 1f else 0f, tween(260))
    }
    val lineColor = color ?: com.xixi.todo.nativeapp.ui.theme.InkMuted
    return this.drawWithContent {
        drawContent()
        val p = progress.value
        if (p > 0.01f) {
            val y = size.height * 0.56f
            drawLine(
                color = lineColor.copy(alpha = 0.72f * p),
                start = Offset(0f, y),
                end = Offset(size.width * p, y),
                strokeWidth = 1.4.dp.toPx()
            )
        }
    }
}
