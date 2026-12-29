package com.xixi.todo.nativeapp.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput

/**
 * 触摸热区重心采样（2026-12-30）：
 *
 * Android 没有「握持手 / 重心」传感器 API，加速度计只能读重力矢量与握持微倾，
 * 平放、躺着、换手都会误判。真正稳定的是拇指落点：统计主内容区每次单指按下
 * 落在屏幕左半还是右半，滑动窗口 + 滞回阈值判定惯用手，驱动添加钮左右换边。
 *
 * 只观察（PointerEventPass.Final），绝不消费事件，不影响任何既有手势。
 */
object HandBias {
    private const val WINDOW = 24
    private const val MIN_SAMPLES = 8
    private const val LEFT_THRESHOLD = 0.62f
    private const val RIGHT_THRESHOLD = 0.38f

    private val samples = ArrayDeque<Boolean>()

    /** @param xRatio 落点 x / 内容宽度，0=最左，1=最右；返回新判定的 "left"/"right" 或 null */
    fun record(xRatio: Float): String? {
        samples.addLast(xRatio < 0.5f)
        while (samples.size > WINDOW) samples.removeFirst()
        if (samples.size < MIN_SAMPLES) return null
        val left = samples.count { it }.toFloat() / samples.size
        return when {
            left >= LEFT_THRESHOLD -> "left"
            left <= RIGHT_THRESHOLD -> "right"
            else -> null
        }
    }

    fun leftRatio(): Float =
        if (samples.isEmpty()) 0f else samples.count { it }.toFloat() / samples.size

    fun reset() { samples.clear() }
}

/** 挂在内容层（不含底栏与弹窗），只观察单指按下位置，不拦事件 */
fun Modifier.observeHandBias(onDetected: (String) -> Unit): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            if (event.type == PointerEventType.Press && event.changes.size == 1) {
                val width = size.width.toFloat()
                if (width > 0f) {
                    val ratio = (event.changes[0].position.x / width).coerceIn(0f, 1f)
                    HandBias.record(ratio)?.let(onDetected)
                }
            }
        }
    }
}
