package com.xixi.todo.nativeapp.ui.liquid.miuix

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.zIndex
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import com.xixi.todo.nativeapp.ui.SafeTap
import com.xixi.todo.nativeapp.ui.TodoIcon
import com.xixi.todo.nativeapp.ui.theme.AccentIndigo
import com.xixi.todo.nativeapp.ui.theme.Ink
import com.xixi.todo.nativeapp.ui.theme.Type
import kotlinx.coroutines.launch
import kotlin.math.sign
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.EdgeLightSource
import top.yukonga.miuix.kmp.material.EdgePeak
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import kotlin.math.abs
import kotlin.math.roundToInt

private val LocalTabScale = staticCompositionLocalOf { { 1f } }

// prism_ui LiquidGlassStyle.pill / lens / lensContent 的指标高光（EdgeStroke）
private val indicatorSpecular = EdgeStroke(
    width = 1.dp,
    bevel = 2.dp,
    color = Color.White.copy(alpha = 0.12f),
    primary = EdgeLightSource(0.5f, -0.3f, -0.05f, Color.White, 1f),
    secondary = EdgeLightSource(0.5f, 0.8f, -0.5f, Color.White, 0.4f),
    peak = EdgePeak.Axial,
)
private val pillSpecular = EdgeStroke(
    width = 1.1.dp,
    bevel = 2.dp,
    color = Color.White.copy(alpha = 0.35f),
    primary = EdgeLightSource(0.5f, -0.3f, -0.05f, Color.White, 1f),
    secondary = EdgeLightSource(0.5f, 0.8f, -0.5f, Color.White, 0.4f),
    peak = EdgePeak.Axial,
)

/**
 * FlSpeak（prism_ui NavigationDock）同款液态玻璃底栏，Miuix + compose-miuix 管线。
 *
 * 关键（与 Kyant 版本的本质区别）：
 *   · `lens()` 来自 Miuix 的 AGSL `liquid_glass.frag` 同款圆角矩形 SDF 折射，
 *     透镜采样 `CombinedBackdrop(backdrop, tabsBackdrop)` —— tabsBackdrop 录的是
 *     alpha(0) 镜像图标层，左右滑动时胶囊边缘会把旁边按钮真实折射进来。
 *   · 平时只画浅色半透明填充（`alpha = 1 - pressProgress`），折射为 0，
 *     透出可见图标；长按 pressProgress→1，折出透镜而非实心白块。
 *   · 拖动/点击统一走 DampedDragAnimation（Animatable + spring，轻微过冲）。
 */
@Composable
fun MiuixGlassBottomBar(
    selected: String,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    keys: List<String> = listOf("all", "pending", "overdue", "done"),
    labels: List<String> = listOf("全部", "未完成", "已逾期", "完成"),
    icons: List<TodoIcon> = listOf(TodoIcon.ALL, TodoIcon.PENDING, TodoIcon.OVERDUE, TodoIcon.DONE)
) {
    val backdrop = LocalMiuixContentBackdrop.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val onSelectUpdated by rememberUpdatedState(onSelect)

    // prism_ui：_barHeight 62 / _barPadding 4 / _edgeMargin 21
    val barHeight = 62.dp
    val pad = 4.dp
    val barShape = RoundedCornerShape(31.dp)   // 底栏 62dp 高，半径 = 高/2（真胶囊）
    val pillShape = RoundedCornerShape(27.dp)  // 指示器 54dp 高，半径 = 高/2
    val containerColor = if (dark) Color(0xFF302B2D).copy(alpha = 0.23f)
                         else Color(0xFFF4F4F4).copy(alpha = 0.25f)
    val pillSaturation = 1.25f  // 轻微饱和度提升

    val tabsBackdrop = if (isRuntimeShaderSupported()) rememberLayerBackdrop() else null
    val combinedBackdrop = if (tabsBackdrop != null && backdrop != null)
        rememberCombinedBackdrop(backdrop, tabsBackdrop) else null

    var tabWidthPx by remember { mutableFloatStateOf(0f) }
    var totalWidthPx by remember { mutableFloatStateOf(0f) }
    val offsetAnimation = remember { Animatable(0f) }
    val rubberBandPx = with(density) { 4.dp.toPx() }
    val panelOffset by remember(rubberBandPx) {
        androidx.compose.runtime.derivedStateOf {
            if (totalWidthPx == 0f) 0f else {
                val fraction = (offsetAnimation.value / totalWidthPx).fastCoerceIn(-1f, 1f)
                rubberBandPx * fraction.sign * EaseOut.transform(abs(fraction))
            }
        }
    }
    val idx = keys.indexOf(selected).coerceAtLeast(0)
    var currentIndex by remember { mutableIntStateOf(idx) }
    // 拖动时的焦点格：胶囊挪到哪里，高亮/放大就跟着到哪里
    var focusIndex by remember { mutableIntStateOf(idx) }
    val lastIndex = keys.lastIndex

    // 手势 lambda 存活期可能跨重组/视图切换，读外部 State 必须走 rememberUpdatedState，
    // 否则会拿着旧格宽/旧总宽度算 indexAt 与 canDrag（卡片视图 3 格尤其容易失效）
    val liveTabWidthPx = rememberUpdatedState(tabWidthPx)
    val liveTotalWidthPx = rememberUpdatedState(totalWidthPx)
    val liveCurrentIndex = rememberUpdatedState(currentIndex)
    val liveFocusIndex = rememberUpdatedState(focusIndex)
    val liveKeys = rememberUpdatedState(keys)

    fun indexAt(positionX: Float): Int {
        val w = liveTabWidthPx.value
        if (w == 0f) return liveCurrentIndex.value
        val horizontalPaddingPx = with(density) { pad.toPx() }
        return ((positionX - horizontalPaddingPx) / w)
            .toInt().coerceIn(0, lastIndex)
    }

    val dampedDrag = remember(scope, keys, density, backdrop) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = idx.toFloat(),
            valueRange = 0f..lastIndex.toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            // 用户指定长按鼓起 1.39 倍（78/56），与 prism_ui pressedScale 同源
            pressedScale = 78f / 56f,
            canDrag = { position -> position.x in 0f..liveTotalWidthPx.value },
            onDragStarted = { position ->
                val start = indexAt(position.x)
                updateValue(start.toFloat())
                focusIndex = start
                SafeTap.tap(null)
            },
            onDragStopped = {
                val targetIndex = targetValue.roundToInt().coerceIn(0, lastIndex)
                focusIndex = targetIndex
                if (liveCurrentIndex.value != targetIndex) {
                    currentIndex = targetIndex
                    onSelectUpdated(liveKeys.value[targetIndex])
                }
                updateValue(targetIndex.toFloat())
                scope.launch { offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f)) }
            },
            onDrag = { _, dragAmount ->
                val w = liveTabWidthPx.value
                if (w > 0f && dragAmount.x != 0f) {
                    updateValue((targetValue + dragAmount.x / w)
                        .fastCoerceIn(0f, lastIndex.toFloat()))
                    val fi = targetValue.roundToInt().coerceIn(0, lastIndex)
                    if (fi != liveFocusIndex.value) focusIndex = fi
                    scope.launch { offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x) }
                }
            }
        )
    }

    // 点按 tab / 切换视图：胶囊直接弹簧滑到目标格（不先 press 鼓起），
    // 高亮与胶囊同步移动，不瞬间跳变
    LaunchedEffect(idx, keys) {
        currentIndex = idx
        focusIndex = idx
        if (dampedDrag.value != idx.toFloat()) dampedDrag.updateValue(idx.toFloat())
    }

    val highlight = if (isRuntimeShaderSupported()) {
        remember(scope, dampedDrag) {
            InteractiveHighlight(
                animationScope = scope,
                position = { size, _ ->
                    Offset((dampedDrag.value + 0.5f) * tabWidthPx + panelOffset, size.height / 2f)
                },
            )
        }
    } else null

    Box(modifier = modifier.fillMaxWidth().navigationBarsPadding()
        .padding(horizontal = 30.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart) {
        // 悬浮添加钮
        Box(
            Modifier.align(Alignment.TopEnd).offset(y = (-62).dp).zIndex(2f).size(52.dp)
                .dropShadow(barShape, Shadow(
                    radius = 16.dp, offset = androidx.compose.ui.unit.DpOffset(0.dp, 6.dp),
                    color = Color.Black.copy(alpha = if (dark) 0.24f else 0.08f)))
                .then(
                    if (backdrop != null && isRuntimeShaderSupported()) Modifier.drawBackdrop(
                        backdrop = backdrop, shape = { pillShape },
                        effects = {
                            blur(14.dp.toPx(), 14.dp.toPx())
                            vibrancy(pillSaturation)
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    ) else Modifier.background(containerColor, barShape)
                )
                .safeClickableAdd(onAdd),
            contentAlignment = Alignment.Center
        ) {
            TodoIcon(TodoIcon.ADD, "添加",
                tint = if (dark) Color(0xFFC7D2FE) else AccentIndigo,
                modifier = Modifier.size(26.dp))
        }

        // ① 底栏半透明毛玻璃背景（实时模糊 + 轻微增艳 + 顶部高光描边 + 双层柔和阴影）
        Box(
            Modifier.fillMaxWidth()
                .graphicsLayer { translationX = panelOffset }
                // prism_ui dockShadows：24dp@(0,8) + 3dp@(0,1)
                .dropShadow(barShape, Shadow(
                    radius = 24.dp, offset = androidx.compose.ui.unit.DpOffset(0.dp, 8.dp),
                    color = Color.Black.copy(alpha = if (dark) 0.24f else 0.08f)))
                .dropShadow(barShape, Shadow(
                    radius = 3.dp, offset = androidx.compose.ui.unit.DpOffset(0.dp, 1.dp),
                    color = Color.Black.copy(alpha = if (dark) 0.12f else 0.04f)))
                .then(
                    if (backdrop != null && isRuntimeShaderSupported()) Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { barShape },
                        effects = {
                            // lens 与 blur 不能同链（会覆盖 blur 使模糊失效），
                            // 边缘折射只放在长按透镜那层单独跑
                            blur(14.dp.toPx(), 14.dp.toPx())
                            vibrancy(pillSaturation)
                        },
                        onDrawSurface = { drawRect(containerColor) },
                        onDrawFront = {
                            drawEdgeStroke(shape = barShape, stroke = pillSpecular, alpha = 0.35f)
                        }
                    ) else Modifier.background(containerColor, barShape)
                )
                .height(barHeight)
        )

        // alpha(0) 图标镜像层：只供 tabsBackdrop 录制，供透镜边缘折射旁边按钮
        if (tabsBackdrop != null && backdrop != null) {
            CompositionLocalProvider(
                LocalTabScale provides { lerp(1f, 1.16f, dampedDrag.pressProgress) }
            ) {
                Row(
                    modifier = Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer { translationX = panelOffset }
                        .then(if (highlight != null) highlight.modifier else Modifier)
                        .height(barHeight)
                        .padding(pad),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    keys.forEachIndexed { i, key ->
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TodoIcon(icons[i], labels[i], tint = AccentIndigo,
                                modifier = Modifier.size(28.dp))
                            androidx.compose.material3.Text(labels[i], color = AccentIndigo,
                                fontSize = Type.TINY, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // ③ 平时浅色半透明填充 + ④ 长按玻璃透镜（共用外层缩放，全程同一枚真胶囊）
        if (tabWidthPx > 0f && combinedBackdrop != null) {
            val tabWidth = with(density) { tabWidthPx.toDp() }
            val indicatorBase = Modifier
                .padding(horizontal = pad)
                .graphicsLayer {
                    translationX = dampedDrag.value * tabWidthPx + panelOffset
                    scaleX = dampedDrag.scaleX
                    scaleY = dampedDrag.scaleY
                    val velocity = dampedDrag.velocity / 10f
                    scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                }
                .height(barHeight - pad * 2)
                .width(tabWidth)

            Box(indicatorBase
                .graphicsLayer { alpha = 1f - dampedDrag.pressProgress }
                .clip(pillShape)
                .background(Color.White.copy(alpha = if (dark) 0.12f else 0.26f)))

            Box(indicatorBase
                .graphicsLayer { alpha = dampedDrag.pressProgress }
                .drawBackdrop(
                    backdrop = combinedBackdrop,
                    shape = { pillShape },
                    effects = {
                        val progress = dampedDrag.pressProgress
                        // 长按玻璃透镜：边缘折射 + 亮边高光，收轻位移避免图标拉丝
                        lens(
                            refractionHeight = 11.2.dp.toPx() * progress,
                            refractionAmount = 7.dp.toPx() * progress,
                            depthEffect = true,
                            chromaticAberration = if (progress > 0.1f) 0.10f * progress else 0f
                        )
                    },
                    onDrawSurface = {
                        drawRect(Color.Black.copy(alpha = 0.045f * dampedDrag.pressProgress))
                    },
                    onDrawFront = {
                        drawEdgeStroke(
                            shape = pillShape, stroke = pillSpecular,
                            alpha = dampedDrag.pressProgress
                        )
                    }
                )
                .innerShadow(shape = pillShape) {
                    InnerShadow(
                        radius = 8.dp * dampedDrag.pressProgress,
                        color = Color.Black.copy(alpha = 0.15f),
                        alpha = dampedDrag.pressProgress,
                    )
                })
        }
        Row(
            modifier = Modifier
                .onSizeChanged { size ->
                    totalWidthPx = size.width.toFloat()
                    tabWidthPx = ((totalWidthPx - with(density) { pad.toPx() * 2 }) / keys.size)
                        .coerceAtLeast(0f)
                }
                .graphicsLayer { translationX = panelOffset }
                .then(if (highlight != null) highlight.modifier.then(highlight.gestureModifier) else Modifier)
                .then(dampedDrag.modifier)
                .height(barHeight)
                .padding(pad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompositionLocalProvider(LocalTabScale provides { lerp(1f, 1.16f, dampedDrag.pressProgress) }) {
                val tabScale = LocalTabScale.current
                keys.forEachIndexed { i, key ->
                    val active = i == focusIndex
                    val tint = if (active) AccentIndigo else Ink
                    val scale by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (active) 1.18f else 1f,
                        animationSpec = spring(0.45f, 780f), label = "tabIcon$i")
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight().graphicsLayer {
                            val s = tabScale()
                            scaleX = s; scaleY = s
                        },
                        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        TodoIcon(icons[i], labels[i], tint = tint,
                            modifier = Modifier.size(28.dp).graphicsLayer {
                                scaleX = scale; scaleY = scale
                            })
                        androidx.compose.material3.Text(labels[i], color = tint,
                            fontSize = Type.TINY, maxLines = 1, softWrap = false,
                            fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.Bold
                                         else androidx.compose.ui.text.font.FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.safeClickableAdd(onClick: () -> Unit): Modifier = this.clickable(
    onClickLabel = "添加待办",
    indication = null,
    interactionSource = androidx.compose.runtime.remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
) { SafeTap.run { onClick() } }
