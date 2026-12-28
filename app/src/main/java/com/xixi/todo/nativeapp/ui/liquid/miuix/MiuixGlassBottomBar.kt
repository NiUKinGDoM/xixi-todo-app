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
    val hapticView = androidx.compose.ui.platform.LocalView.current
    val scope = rememberCoroutineScope()
    val onSelectUpdated by rememberUpdatedState(onSelect)

    // prism_ui：_barHeight 62 / _barPadding 4 / _edgeMargin 21
    val barHeight = 62.dp
    val pad = 4.dp
    val pillShape = CircleShape
    val containerColor = if (dark) Color(0xFF302B2D).copy(alpha = 0.34f)
                         else Color(0xFFF4F4F4).copy(alpha = 0.36f)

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

    // 手势回调存活期跨重组，读外部 State 必须取最新值，
    // 否则卡片视图（3 格）会拿着普通视图（4 格）的旧格宽算位置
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
        // 拖动经过的格子：每跨过一格给一次轻触觉反馈（尊重「震动反馈」开关）
        var lastHapticIndex = idx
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
                lastHapticIndex = start
                SafeTap.tap(hapticView)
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
                    val next = (targetValue + dragAmount.x / w)
                        .fastCoerceIn(0f, lastIndex.toFloat())
                    updateValue(next)
                    // 用手指实时目标格算焦点与震动点，不用滞后的 targetValue
                    val fi = next.roundToInt().coerceIn(0, lastIndex)
                    if (fi != liveFocusIndex.value) focusIndex = fi
                    if (fi != lastHapticIndex) {
                        lastHapticIndex = fi
                        SafeTap.tap(hapticView)
                    }
                    scope.launch { offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x) }
                }
            }
        )
    }

    LaunchedEffect(idx, keys) {
        if (currentIndex != idx || dampedDrag.value != idx.toFloat()) {
            currentIndex = idx
            focusIndex = idx
            dampedDrag.animateToValue(idx.toFloat())
        }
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
                .dropShadow(pillShape, Shadow(
                    radius = 16.dp, offset = androidx.compose.ui.unit.DpOffset(0.dp, 6.dp),
                    color = Color.Black.copy(alpha = if (dark) 0.24f else 0.08f)))
                .then(
                    if (backdrop != null && isRuntimeShaderSupported()) Modifier.drawBackdrop(
                        backdrop = backdrop, shape = { pillShape },
                        effects = {
                            vibrancy()
                            blur(4.dp.toPx(), 4.dp.toPx())
                            lens(refractionHeight = 24.dp.toPx(), refractionAmount = 24.dp.toPx())
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    ) else Modifier.background(containerColor, pillShape)
                )
                .safeClickableAdd(onAdd),
            contentAlignment = Alignment.Center
        ) {
            TodoIcon(TodoIcon.ADD, "添加",
                tint = if (dark) Color(0xFFC7D2FE) else AccentIndigo,
                modifier = Modifier.size(26.dp))
        }

        Row(
            modifier = Modifier
                .onSizeChanged { size ->
                    totalWidthPx = size.width.toFloat()
                    tabWidthPx = ((totalWidthPx - with(density) { pad.toPx() * 2 }) / keys.size)
                        .coerceAtLeast(0f)
                }
                .graphicsLayer { translationX = panelOffset }
                // prism_ui dockShadows：24dp@(0,8) + 3dp@(0,1)
                .dropShadow(pillShape, Shadow(
                    radius = 24.dp, offset = androidx.compose.ui.unit.DpOffset(0.dp, 8.dp),
                    color = Color.Black.copy(alpha = if (dark) 0.24f else 0.08f)))
                .dropShadow(pillShape, Shadow(
                    radius = 3.dp, offset = androidx.compose.ui.unit.DpOffset(0.dp, 1.dp),
                    color = Color.Black.copy(alpha = if (dark) 0.12f else 0.04f)))
                .then(
                    if (backdrop != null && isRuntimeShaderSupported()) Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { pillShape },
                        effects = {
                            vibrancy()
                            blur(4.dp.toPx(), 4.dp.toPx())
                            lens(refractionHeight = 20.dp.toPx(), refractionAmount = 20.dp.toPx())
                        },
                        onDrawSurface = { drawRect(containerColor) },
                        onDrawFront = {
                            drawEdgeStroke(shape = pillShape, stroke = pillSpecular, alpha = 0.75f)
                        }
                    ) else Modifier.background(containerColor, pillShape)
                )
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
                        .drawBackdrop(
                            backdrop = backdrop, shape = { pillShape },
                            effects = {
                                vibrancy()
                                blur(4.dp.toPx(), 4.dp.toPx())
                            },
                            onDrawSurface = { drawRect(containerColor) }
                        )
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

        // 选中胶囊指示器：平时浅色半透明填充，长按用 Miuix lens() 变玻璃透镜
        if (tabWidthPx > 0f && combinedBackdrop != null) {
            val tabWidth = with(density) { tabWidthPx.toDp() }
            Box(
                modifier = Modifier
                    .padding(horizontal = pad)
                    .graphicsLayer {
                        val progressOffset = dampedDrag.value * tabWidthPx
                        translationX = progressOffset + panelOffset
                    }
                    .drawBackdrop(
                        backdrop = combinedBackdrop,
                        shape = { pillShape },
                        effects = {
                            val progress = dampedDrag.pressProgress
                            // FlSpeak lensContent：refraction 14 / bevel 11.2 / dispersion 3.6
                            lens(
                                refractionHeight = 11.2.dp.toPx() * progress,
                                refractionAmount = 14.dp.toPx() * progress,
                                depthEffect = true,
                                chromaticAberration = if (progress > 0.1f) 0.5f * progress else 0f
                            )
                        },
                        layerBlock = {
                            scaleX = dampedDrag.scaleX
                            scaleY = dampedDrag.scaleY
                            val velocity = dampedDrag.velocity / 10f
                            scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                            scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                        },
                        onDrawSurface = {
                            val progress = dampedDrag.pressProgress
                            // prism_ui：平时浅色半透明填充；长按时淡出变透明玻璃透镜
                            // 另加 endShade=0.045 让透镜边缘压暗出立体感
                            drawRect(
                                color = Color.White.copy(alpha = if (dark) 0.12f else 0.26f),
                                alpha = 1f - progress
                            )
                            drawRect(Color.Black.copy(alpha = 0.045f * progress))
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
                    }
                    .height(barHeight - pad * 2)
                    .width(tabWidth),
            )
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
