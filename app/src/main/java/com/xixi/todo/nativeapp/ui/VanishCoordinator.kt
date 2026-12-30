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
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 鸿蒙式粒子消散调度（沿用 FadeOutParticle 原版运动与擦除，仅粒子改半透明红/绿）：
 * · 删除 700ms 先快后慢，约 0.8（560ms）时提交数据，animateItem 平滑补位
 * · 批量默认 65ms 错开；先启动的卡片粒子时长按错开跨度补齐，统一提交时都接近尾声
 * · 低端机（isLowRamDevice 或 ≤2 核）自动降级为普通动画，不做粒子采样
 * · 撤销/恢复时 reset() 把卡片还原
 */
class VanishCoordinator(
    private val scope: CoroutineScope,
    private val enabled: () -> Boolean,
    private val lowEnd: Boolean
) {
    val states: SnapshotStateMap<String, TintedFadeOutState> = mutableStateMapOf()
    var vanishingIds: Set<String> by mutableStateOf(emptySet())
        private set
    /** 完成前先划掉标题的卡片（划掉 260ms → 粒子消散 → 提交完成） */
    var strikeIds: Set<String> by mutableStateOf(emptySet())
        private set
    /** 取消完成/恢复时淡入的卡片 */
    var restoringIds: Set<String> by mutableStateOf(emptySet())
        private set

    val active: Boolean get() = enabled() && !lowEnd
    fun isLowEnd(): Boolean = lowEnd

    fun isVanishing(id: String): Boolean = id in vanishingIds
    fun isStriking(id: String): Boolean = id in strikeIds
    fun isRestoring(id: String): Boolean = id in restoringIds
    fun stateFor(id: String): TintedFadeOutState? = states[id]
    fun tintFor(id: String): Color =
        if (states[id]?.kind == VanishKind.COMPLETE) Color(0xFF35C08A) else Color(0xFFFF5A5F)

    fun vanishThen(
        ids: List<String>,
        kind: VanishKind = VanishKind.DELETE,
        staggerMs: Long = 65L,
        preDelayMs: Long = 0L,
        onCommit: () -> Unit
    ) {
        if (!active || ids.isEmpty()) { onCommit(); return }
        val unique = ids.distinct()
        unique.forEach { states.putIfAbsent(it, TintedFadeOutState(kind)) }
        vanishingIds = vanishingIds + unique
        scope.launch {
            if (preDelayMs > 0L) delay(preDelayMs)
            // 错开跨度：所有卡片在同一时刻接近尾声，随后统一提交让 animateItem 平滑补位
            val span = if (unique.size > 1 && staggerMs > 0L) (unique.size - 1) * staggerMs else 0L
            val duration = 700L + span
            unique.forEachIndexed { idx, id ->
                if (idx > 0 && staggerMs > 0L) delay(staggerMs)
                states[id]?.start(duration.toInt())
            }
            delay(560L)   // triggerFinishAt ≈ 0.8，让后续事项平滑补位
            vanishingIds = vanishingIds - unique.toSet()
            strikeIds = strikeIds - unique.toSet()
            unique.forEach { states.remove(it) }
            onCommit()
        }
    }

    /** 完成大项：先划掉标题（260ms），再绿色粒子消散，最后提交完成与喝彩 */
    fun completeThen(id: String, onCommit: () -> Unit) {
        if (!active) { onCommit(); return }
        strikeIds = strikeIds + id
        vanishThen(listOf(id), kind = VanishKind.COMPLETE, staggerMs = 0L,
            preDelayMs = 260L, onCommit = onCommit)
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
