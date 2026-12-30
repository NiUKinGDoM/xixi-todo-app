package com.xixi.todo.nativeapp.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import com.github.hoomanmmd.fadeoutparticle.compose.FadeOutParticleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 鸿蒙式粒子消散调度（基于 FadeOutParticle compose 2.0.6）：
 * · 删除/完成先播 700ms 先快后慢的带原色粒子飘散，约 0.8（560ms）时提交数据，补位提前开始
 * · 批量波浪默认 65ms 错开；先启动的卡片粒子时长按错开跨度补齐，保证统一提交时所有卡片
 *   都接近尾声，不会出现「第一波播完、空框等着最后波」的空白停留
 * · 低端机（isLowRamDevice 或 ≤2 核）自动降级为普通动画，不做粒子采样
 * · 撤销/恢复时 reset() 把卡片还原
 */
class VanishCoordinator(
    private val scope: CoroutineScope,
    private val enabled: () -> Boolean,
    private val lowEnd: Boolean
) {
    val states: SnapshotStateMap<String, FadeOutParticleState> = mutableStateMapOf()
    var vanishingIds: Set<String> by mutableStateOf(emptySet())
        private set
    /** 完成前先划掉标题的卡片（划掉 260ms → 粒子消散 → 提交完成） */
    var strikeIds: Set<String> by mutableStateOf(emptySet())
        private set
    /** 取消完成/恢复时淡入的卡片 */
    var restoringIds: Set<String> by mutableStateOf(emptySet())
        private set

    val active: Boolean get() = enabled() && !lowEnd

    fun isVanishing(id: String): Boolean = id in vanishingIds
    fun isStriking(id: String): Boolean = id in strikeIds
    fun isRestoring(id: String): Boolean = id in restoringIds
    fun stateFor(id: String): FadeOutParticleState? = states[id]

    fun vanishThen(
        ids: List<String>,
        staggerMs: Long = 65L,
        preDelayMs: Long = 0L,
        onCommit: () -> Unit
    ) {
        if (!active || ids.isEmpty()) { onCommit(); return }
        val unique = ids.distinct()
        unique.forEach { states.putIfAbsent(it, FadeOutParticleState()) }
        vanishingIds = vanishingIds + unique
        scope.launch {
            if (preDelayMs > 0L) delay(preDelayMs)
            // 错开跨度：所有卡片在同一时刻接近尾声，随后统一提交让 animateItem 平滑补位
            val span = if (unique.size > 1 && staggerMs > 0L) (unique.size - 1) * staggerMs else 0L
            val duration = 700L + span
            unique.forEachIndexed { idx, id ->
                if (idx > 0 && staggerMs > 0L) delay(staggerMs)
                states[id]?.start(durationMillis = duration.toInt())
            }
            delay(560L)   // triggerFinishAt ≈ 0.8，让后续事项平滑补位
            vanishingIds = vanishingIds - unique.toSet()
            strikeIds = strikeIds - unique.toSet()
            unique.forEach { states.remove(it) }
            onCommit()
        }
    }

    /** 完成大项：先划掉标题（260ms），再整卡粒子消散，最后提交完成与喝彩 */
    fun completeThen(id: String, onCommit: () -> Unit) {
        if (!active) { onCommit(); return }
        strikeIds = strikeIds + id
        vanishThen(listOf(id), staggerMs = 0L, preDelayMs = 260L, onCommit = onCommit)
    }

    /** 取消完成/撤销恢复：260ms 淡入，不生硬出现 */
    fun restoreWithFade(id: String, onCommit: () -> Unit) {
        if (!active) { onCommit(); return }
        restoringIds = restoringIds + id
        onCommit()
        scope.launch {
            delay(260L)
            restoringIds = restoringIds - id
        }
    }

    fun reset(id: String) {
        states[id]?.reset()
        states.remove(id)
        vanishingIds = vanishingIds - id
        strikeIds = strikeIds - id
    }
}

@Composable
fun rememberVanishCoordinator(
    ctx: Context,
    scope: CoroutineScope,
    enabled: () -> Boolean
): VanishCoordinator {
    val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val lowEnd = am?.isLowRamDevice == true || Runtime.getRuntime().availableProcessors() <= 2
    return remember(scope, ctx) { VanishCoordinator(scope, enabled, lowEnd) }
}
