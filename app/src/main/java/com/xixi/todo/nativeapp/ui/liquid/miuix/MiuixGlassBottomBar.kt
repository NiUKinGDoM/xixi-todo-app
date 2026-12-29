package com.xixi.todo.nativeapp.ui.liquid.miuix

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.zIndex
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import com.xixi.todo.nativeapp.ui.SafeTap
import com.xixi.todo.nativeapp.ui.TodoIcon
import com.xixi.todo.nativeapp.ui.theme.AccentIndigo
import com.xixi.todo.nativeapp.ui.theme.Ink
import com.xixi.todo.nativeapp.ui.theme.InkSecondary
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
    /** 弹窗打开时隐藏添加钮，避免从弹窗边缘透出 */
    hideAddButton: Boolean = false,
    /** 添加钮与底栏并排同一排、独立玻璃圆；true=左侧（左手握持），false=右侧（右手握持） */
    addOnLeft: Boolean = false,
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
    // 添加钮与底栏并排同一排、同高齐平：底栏缩窄让出 addSize + addGap，圆钮仍是独立玻璃体
    val addSize = barHeight
    val addGap = 8.dp
    val pillShape = CircleShape
    val containerColor = if (dark) Color(0xFF302B2D).copy(alpha = 0.34f)
                         else Color(0xFFF4F4F4).copy(alpha = 0.36f)

    val tabsBackdrop = if (isRuntimeShaderSupported()) rememberLayerBackdrop() else null
    val combinedBackdrop = if (tabsBackdrop != null && backdrop != null)
        rememberCombinedBackdrop(backdrop, tabsBackdrop) else null

    var tabWidthPx by remember { mutableFloatStateOf(0f) }
    var totalWidthPx by remember { mutableFloatStateOf(0f) }
    val offsetAnimation = remember { Animatable(0f) }
    // 拖动期把即时位移写进普通 State（非 suspend、零协程），松手再交给弹簧回弹；
    // 面板橡皮筋偏移 = 回弹动画值 + 拖动即时值，手感和原版完全一致
    var panelDragPx by remember { mutableFloatStateOf(0f) }
    var offsetJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val rubberBandPx = with(density) { 4.dp.toPx() }
    val panelOffset by remember(rubberBandPx) {
        androidx.compose.runtime.derivedStateOf {
            if (totalWidthPx == 0f) 0f else {
                val fraction = ((offsetAnimation.value + panelDragPx) / totalWidthPx).fastCoerceIn(-1f, 1f)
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

    val dragSlopPx = with(density) { 4.dp.toPx() }
    val dampedDrag = remember(scope, keys, density, backdrop) {
        // 拖动经过的格子：每跨过一格给一次轻触觉反馈（尊重「震动反馈」开关）
        var lastHapticIndex = idx
        var movedPx = 0f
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
                // 取消上一次未结束的回弹，保留其当前值作为本次拖动基准，避免跳位
                offsetJob?.cancel()
                val start = indexAt(position.x)
                updateValue(start.toFloat())
                focusIndex = start
                lastHapticIndex = start
                movedPx = 0f
                SafeTap.tap(hapticView)
            },
            onDragStopped = {
                val targetIndex = targetValue.roundToInt().coerceIn(0, lastIndex)
                focusIndex = targetIndex
                if (liveCurrentIndex.value != targetIndex) {
                    currentIndex = targetIndex
                    onSelectUpdated(liveKeys.value[targetIndex])
                } else if (movedPx < dragSlopPx) {
                    // 轻点当前已选中的格子：也回调上层（用于双击回顶 / 卡片视图双击回默认栏）
                    onSelectUpdated(liveKeys.value[targetIndex])
                }
                updateValue(targetIndex.toFloat())
                val drag = panelDragPx
                panelDragPx = 0f
                offsetJob = scope.launch {
                    offsetAnimation.snapTo(offsetAnimation.value + drag)
                    offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                }
            },
            onDrag = { _, dragAmount ->
                movedPx += kotlin.math.abs(dragAmount.x)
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
                    // 直接累加即时位移，不再每帧 launch 协程
                    panelDragPx += dragAmount.x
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

    // 添加钮左右换边：0f=右侧（右手），1f=左侧（左手）；底栏同步让位平移
    val sideProgress = remember { Animatable(if (addOnLeft) 1f else 0f) }
    var sideInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(addOnLeft) {
        if (!sideInitialized) {
            sideInitialized = true
            sideProgress.snapTo(if (addOnLeft) 1f else 0f)
        } else {
            SafeTap.tap(hapticView)
            sideProgress.animateTo(
                targetValue = if (addOnLeft) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f)
            )
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth().navigationBarsPadding()
        .padding(horizontal = 30.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart) {
        // 底栏缩窄让出「圆钮 + 间隙」，两者同一排；各自独立玻璃体，不共用胶囊
        val barWidth = (maxWidth - addSize - addGap).coerceAtLeast(0.dp)
        val addSizePx = with(density) { addSize.toPx() }
        val addTravelPx = (with(density) { maxWidth.toPx() } - addSizePx).coerceAtLeast(0f)
        val barShiftPx = with(density) { (addSize + addGap).toPx() }
        val addCenterYPx = with(density) { ((barHeight - addSize) / 2f).toPx().roundToInt() }
        val sideTarget = if (addOnLeft) 1f else 0f

        // 添加钮：与底栏并排同一排、垂直居中，独立液态玻璃圆
        Box(
            Modifier.align(Alignment.TopStart)
                .offset {
                    IntOffset(
                        ((1f - sideProgress.value) * addTravelPx).roundToInt(),
                        addCenterYPx
                    )
                }
                .zIndex(2f).size(addSize)
                .graphicsLayer {
                    // 绘制期读 State：滑动中轻微鼓起，零重组
                    val bulge = 1f + 0.07f * (abs(sideProgress.value - sideTarget) * 4f)
                        .fastCoerceIn(0f, 1f)
                    scaleX = bulge; scaleY = bulge
                }
                .alpha(if (hideAddButton) 0f else 1f)
                // ★与底栏完全同一套材质：双层柔和阴影 + vibrancy + blur(4dp) + lens(20dp)
                //   + 顶部细高光，仅形状不同（独立圆钮），不再单独一套折射参数
                .dropShadow(pillShape, Shadow(
                    radius = 24.dp, offset = androidx.compose.ui.unit.DpOffset(0.dp, 8.dp),
                    color = Color.Black.copy(alpha = if (dark) 0.24f else 0.08f)))
                .dropShadow(pillShape, Shadow(
                    radius = 3.dp, offset = androidx.compose.ui.unit.DpOffset(0.dp, 1.dp),
                    color = Color.Black.copy(alpha = if (dark) 0.12f else 0.04f)))
                .then(
                    if (backdrop != null && isRuntimeShaderSupported()) Modifier.drawBackdrop(
                        backdrop = backdrop, shape = { pillShape },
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
                .safeClickableAdd(onAdd),
            contentAlignment = Alignment.Center
        ) {
            TodoIcon(TodoIcon.ADD, "添加",
                tint = if (dark) Color(0xFFC7D2FE) else AccentIndigo,
                modifier = Modifier.size(28.dp))
        }

        Row(
            modifier = Modifier
                .width(barWidth)
                .onSizeChanged { size ->
                    totalWidthPx = size.width.toFloat()
                    tabWidthPx = ((totalWidthPx - with(density) { pad.toPx() * 2 }) / keys.size)
                        .coerceAtLeast(0f)
                }
                .graphicsLayer { translationX = panelOffset + sideProgress.value * barShiftPx }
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
                        .width(barWidth)
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer { translationX = panelOffset + sideProgress.value * barShiftPx }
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
                        translationX = progressOffset + panelOffset + sideProgress.value * barShiftPx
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
private fun Modifier.safeClickableAdd(onClick: () -> Unit): Modifier {
    // ★所有悬浮按钮统一震动反馈（受「震动反馈」开关控制）
    val view = androidx.compose.ui.platform.LocalView.current
    return this.clickable(
        onClickLabel = "添加待办",
        indication = null,
        interactionSource = androidx.compose.runtime.remember {
            androidx.compose.foundation.interaction.MutableInteractionSource()
        }
    ) {
        SafeTap.tap(view)
        SafeTap.run { onClick() }
    }
}

/**
 * 删除撤销操作条 —— 与底栏同源的 Miuix 液态玻璃（v1.0.5.8 重做）。
 *
 * 用户否定了原先的深色小胶囊（「太小气、不符合设计语言」）：
 *   · 宽度与底栏对齐（左右 30dp 边距）、圆角 26dp 与卡片同语汇
 *   · 同一套 vibrancy + blur(4dp) + lens(20dp) + 双层投影 + EdgeStroke 高光
 *   · 左侧撤销圆章 + 主/副文案 + 右侧「撤销」胶囊按钮 + 底部倒计时进度线
 *   · 进出场淡入上滑，不弹确认框、不阻断操作
 */
/**
 * 删除撤销浮层（2026-12-30 重做：与底栏同源的真胶囊液态玻璃）。
 *  · 全圆角 26dp / 高 52dp / 自适应宽度，贴合 iOS 26 Liquid Glass 语汇
 *  · vibrancy 2.0–2.15 + blur 6dp + lens 22dp + 双层投影 + EdgeStroke + InnerShadow，
 *    表面带足够玻璃膜不透明度，浅色背景下也能明显看出是浮起的玻璃，不会糊进页面
 *  · 单行简洁布局：回退箭头 + 删除文案 + 倒计时 + 同源玻璃「撤销」按钮 + 底部倒计时进度线
 */
@Composable
fun UndoGlassBanner(
    visible: Boolean,
    text: String,
    seconds: Int,
    totalSeconds: Int = 5,
    dark: Boolean,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backdrop = LocalMiuixContentBackdrop.current
    val hapticView = androidx.compose.ui.platform.LocalView.current
    val shape = RoundedCornerShape(26.dp)
    val accent = AccentIndigo
    val secondary = InkSecondary
    val containerColor = if (dark) Color(0xFF2E2A34).copy(alpha = 0.52f)
                         else Color(0xFFF2F5FF).copy(alpha = 0.72f)
    val sheen = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.16f else 0.42f),
            Color.Transparent
        )
    )
    val progress by animateFloatAsState(
        targetValue = (seconds.toFloat() / totalSeconds.coerceAtLeast(1)).fastCoerceIn(0f, 1f),
        animationSpec = tween(900), label = "undoProgress"
    )
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 3 },
        exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 3 },
        modifier = modifier.zIndex(3f)
    ) {
        Box(
            modifier = Modifier
                // 紧凑胶囊：与添加钮同高水平对齐，宽度自适应但不喧宾夺主
                .widthIn(min = 190.dp, max = 216.dp)
                .height(52.dp)
                .dropShadow(shape, Shadow(
                    radius = 28.dp, offset = DpOffset(0.dp, 10.dp),
                    color = Color.Black.copy(alpha = if (dark) 0.32f else 0.14f)))
                .dropShadow(shape, Shadow(
                    radius = 4.dp, offset = DpOffset(0.dp, 2.dp),
                    color = Color.Black.copy(alpha = if (dark) 0.16f else 0.07f)))
                .then(
                    if (backdrop != null && isRuntimeShaderSupported()) Modifier.drawBackdrop(
                        backdrop = backdrop, shape = { shape },
                        effects = {
                            vibrancy(if (dark) 2.0f else 2.15f)
                            blur(6.dp.toPx(), 6.dp.toPx())
                            lens(
                                refractionHeight = 22.dp.toPx(),
                                refractionAmount = 22.dp.toPx(),
                                depthEffect = true,
                                chromaticAberration = 0.45f
                            )
                        },
                        onDrawSurface = {
                            drawRect(containerColor)
                            drawRect(sheen, alpha = 0.65f)
                        },
                        onDrawFront = {
                            drawEdgeStroke(shape = shape, stroke = pillSpecular, alpha = 1f)
                        }
                    ) else Modifier.background(containerColor, shape)
                )
                .innerShadow(shape = shape) {
                    InnerShadow(radius = 10.dp, color = Color.Black.copy(alpha = 0.20f), alpha = 0.9f)
                }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 14.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // ★进度条只放在左侧文案下方，绝不延伸到右侧「撤销」按钮下面
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(18.dp)) {
                            val u = size.minDimension / 24f
                            val st = Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            val arrow = Path().apply {
                                moveTo(9f * u, 14f * u); lineTo(4f * u, 9f * u); lineTo(9f * u, 4f * u)
                            }
                            drawPath(arrow, accent, style = st)
                            val tail = Path().apply {
                                moveTo(4f * u, 9f * u); lineTo(14.5f * u, 9f * u)
                                arcTo(
                                    rect = androidx.compose.ui.geometry.Rect(9f * u, 9f * u, 20f * u, 20f * u),
                                    startAngleDegrees = -90f, sweepAngleDegrees = 180f, forceMoveTo = false
                                )
                                lineTo(11f * u, 20f * u)
                            }
                            drawPath(tail, accent, style = st)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(text, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(4.dp))
                        Text("${seconds}s", color = secondary, fontSize = 10.sp, maxLines = 1)
                    }
                    Spacer(Modifier.height(4.dp))
                    Canvas(Modifier.fillMaxWidth().height(2.5.dp)) {
                        val r = CornerRadius(size.height / 2f, size.height / 2f)
                        drawRoundRect(color = secondary.copy(alpha = 0.22f), size = size, cornerRadius = r)
                        if (progress > 0.01f) {
                            drawRoundRect(color = accent.copy(alpha = 0.90f),
                                size = Size(size.width * progress, size.height), cornerRadius = r)
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier.height(38.dp).clip(CircleShape)
                        .then(
                            if (backdrop != null && isRuntimeShaderSupported()) Modifier.drawBackdrop(
                                backdrop = backdrop, shape = { CircleShape },
                                effects = {
                                    vibrancy(1.95f)
                                    blur(3.dp.toPx(), 3.dp.toPx())
                                    lens(refractionHeight = 14.dp.toPx(), refractionAmount = 14.dp.toPx(),
                                        depthEffect = true, chromaticAberration = 0.3f)
                                },
                                onDrawSurface = {
                                    drawRect(if (dark) Color.White.copy(alpha = 0.22f)
                                             else accent.copy(alpha = 0.16f))
                                    drawRect(sheen, alpha = 0.5f)
                                },
                                onDrawFront = {
                                    drawEdgeStroke(shape = CircleShape, stroke = pillSpecular, alpha = 1f)
                                }
                            ) else Modifier.background(
                                if (dark) Color.White.copy(alpha = 0.18f)
                                else accent.copy(alpha = 0.14f), CircleShape)
                        )
                        .safeClickableUndo {
                            SafeTap.tap(hapticView)
                            onUndo()
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("撤销", color = if (dark) Color.White else accent,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Modifier.safeClickableUndo(onClick: () -> Unit): Modifier = this.clickable(
    onClickLabel = "撤销删除",
    indication = null,
    interactionSource = androidx.compose.runtime.remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
) { SafeTap.run("撤销删除", onClick) }
