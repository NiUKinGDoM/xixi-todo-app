package com.xixi.todo.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xixi.todo.nativeapp.data.Todo
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.xixi.todo.nativeapp.ui.liquid.LocalContentBackdrop
import com.xixi.todo.nativeapp.ui.liquid.liquidGlassSurface
import com.xixi.todo.nativeapp.ui.liquid.glassStatic
import com.xixi.todo.nativeapp.ui.theme.AccentIndigo
import com.xixi.todo.nativeapp.ui.theme.DangerRed
import com.xixi.todo.nativeapp.ui.theme.Ink
import com.xixi.todo.nativeapp.ui.theme.InkMuted
import com.xixi.todo.nativeapp.ui.theme.InkSecondary
import com.xixi.todo.nativeapp.ui.theme.LocalIsDark
import androidx.compose.ui.platform.LocalDensity
import com.xixi.todo.nativeapp.ui.theme.Radii
import com.xixi.todo.nativeapp.ui.theme.Type

/**
 * 顶栏 —— 跟底栏同款真玻璃（不再是一块白板）：
 *  · 玻璃铺到屏幕最顶（含状态栏），不在状态栏下沿留接缝
 *  · 左边标题用 TITLE 档、加粗；右边「未完成 N」做成淡色徽章 + 设置图标成组
 *  · 下沿 18dp 羽化渐隐，内容从玻璃下轧过去
 */
/**
 * 多选模式顶栏：替代 TopBar，显示已选数量 + 批量操作（完成/置顶/删除）+ 退出。
 * 跟 TopBar 同一套玻璃 + 羽化，不破坏视觉一致性。
 */
@Composable
fun MultiSelectBar(
    selectedCount: Int,
    isDark: Boolean,
    onExit: () -> Unit,
    onSelectAll: () -> Unit,
    onDone: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bd = LocalContentBackdrop.current
    val density = LocalDensity.current
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val total = statusTop + 54.dp + 18.dp
    val solidFraction = ((statusTop + 54.dp).value / total.value).coerceIn(0f, 0.98f)
    val bgTop = if (isDark) Color(0xFF0B1120) else Color(0xFFF7F8FD)
    Box(modifier = modifier.fillMaxWidth().height(total)) {
        if (com.xixi.todo.nativeapp.ui.liquid.LiquidGlass.gpuEffectsUsable && bd != null) {
            val effects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = {
                try { blur(radius = 10.dp.toPx()) } catch (t: Throwable) {}
            }
            Box(Modifier.fillMaxSize()
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(brush = topFeatherBrush(solidFraction, Color.White),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                }
                .drawBackdrop(backdrop = bd, shape = { androidx.compose.ui.graphics.RectangleShape },
                    effects = effects, highlight = null, shadow = null, innerShadow = null,
                    layerBlock = null))
        }
        Box(Modifier.fillMaxSize().drawWithContent {
            drawContent()
            drawRect(brush = topFeatherBrush(solidFraction, bgTop, peak = if (isDark) 0.34f else 0.28f))
        })
        Row(Modifier.fillMaxWidth().padding(top = statusTop).height(54.dp)
            .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            // 退出多选
            Box(Modifier.size(34.dp).glassStatic(corner = 9, veil = 0.3f, flat = true)
                .safeClickable(onClickLabel = "退出多选", onClick = onExit),
                contentAlignment = Alignment.Center) {
                TodoIcon(TodoIcon.CHECK, "退出多选", tint = InkSecondary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text("已选 $selectedCount", color = Ink, fontWeight = FontWeight.Bold,
                fontSize = Type.TITLE, modifier = Modifier.weight(1f))
            // 批量操作：全选/完成/置顶/删除（方玻璃小钮）
            listOf("全选" to onSelectAll, "完成" to onDone, "置顶" to onPin, "删除" to onDelete)
                .forEach { (label, action) ->
                    Box(Modifier.height(30.dp).glassStatic(corner = 8, veil = 0.25f, flat = true)
                        .safeClickable(onClickLabel = label, onClick = action)
                        .padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                        Text(label, color = if (label == "删除") DangerRed else Ink,
                            fontSize = Type.TINY, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.width(5.dp))
                }
        }
    }
}

@Composable
fun TopBar(title: String, isDark: Boolean, onToggleTheme: () -> Unit,
           onSettings: () -> Unit, onEditTitle: () -> Unit = {}, modifier: Modifier = Modifier) {
    val bd = LocalContentBackdrop.current
    val dark = isDark
    val density = LocalDensity.current
    // 顶栏铺到屏幕最顶（含状态栏），不在状态栏下沿留接缝
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    // 顶栏行高 54dp + 下沿羽化 18dp（与全局设计档位一致）
    val solidPart = statusTop + 54.dp
    val total = solidPart + 18.dp
    val solidFraction = (solidPart.value / total.value).coerceIn(0f, 0.98f)
    val bgTop = if (dark) Color(0xFF0B1120) else Color(0xFFF7F8FD)

    // 14dp 高斯模糊：把滚到玻璃底下的内容"化掉"（22dp 在滚动时每帧全屏重算过慢，
    //   14dp 视觉上仍足够化开文字，GPU 成本明显下降）。驱动异常兜住。
    // ★低版本 / 软件渲染（gpuEffectsUsable=false）自动跳过这层，只留羽化膜，绝不崩。
    val blurEffects: BackdropEffectScope.() -> Unit = remember {
        {
            try {
                blur(radius = 10.dp.toPx())
            } catch (t: Throwable) { /* 没有模糊就只剩膜色，视觉降级不崩 */ }
        }
    }
    val rectShape: () -> androidx.compose.ui.graphics.Shape = remember { { androidx.compose.ui.graphics.RectangleShape } }

    Box(modifier = modifier.fillMaxWidth().height(total)) {
        // ① 真模糊层（同徒步小记）：采样页面内容 + 羽化蒙版把下沿"化开"
        if (com.xixi.todo.nativeapp.ui.liquid.LiquidGlass.gpuEffectsUsable && bd != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = topFeatherBrush(solidFraction, Color.White),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                        )
                    }
                    .drawBackdrop(backdrop = bd, shape = rectShape, effects = blurEffects,
                        highlight = null, shadow = null, innerShadow = null, layerBlock = null)
            )
        }
        // ② 膜色（同一根羽化曲线）：薄薄一层压住滚过去的字，不透字又能看见模糊起伏
        Box(
            Modifier.fillMaxSize().drawWithContent {
                drawContent()
                drawRect(brush = topFeatherBrush(solidFraction, bgTop,
                    peak = if (dark) 0.34f else 0.26f))
            }
        )
        // ③ 标题行（永远清晰，不参与羽化）
        Row(
            Modifier.fillMaxWidth().padding(top = statusTop).height(54.dp)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 标题可点击改名（同徒步小记）：点一下弹出改名框
            Text(
                title, color = Ink, fontWeight = FontWeight.Bold,
                fontSize = Type.TITLE, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .safeClickable(onClickLabel = "修改标题", onClick = onEditTitle)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Spacer(Modifier.width(8.dp))
            // ★2026-12-10 用户要求去掉顶栏「未完成 N」数量框，标题右边直接放主题/设置钮。
            // 深浅主题切换钮（方玻璃，跟设置同一套），放在设置按钮旁边
            Box(
                Modifier
                    .size(34.dp)
                    .glassStatic(corner = 9, veil = 0.30f, flat = true)
                    .safeClickable(onClickLabel = "切换深浅色", onClick = onToggleTheme),
                contentAlignment = Alignment.Center
            ) {
                TodoIcon(
                    if (dark) TodoIcon.SUN else TodoIcon.MOON,
                    if (dark) "切换到浅色" else "切换到深色",
                    tint = InkSecondary, modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            // ★设置按钮改成方的（圆角方玻璃块），不再用圆形 IconButton
            Box(
                Modifier
                    .size(34.dp)
                    .glassStatic(corner = 9, veil = 0.30f, flat = true)
                    .safeClickable(onClickLabel = "设置", onClick = onSettings),
                contentAlignment = Alignment.Center
            ) {
                TodoIcon(TodoIcon.SETTINGS, "设置", tint = InkSecondary, modifier = Modifier.size(21.dp))
            }
        }
    }
}

/** 羽化曲线 smoothstep：比线性柔和，肉眼看不出分段 */
private fun topFeatherAlpha(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return 1f - (x * x * (3f - 2f * x))
}

/** 上实下虚的竖向蒙版：solidFraction 以上全实，之后 smoothstep 渐隐到 0 */
private fun topFeatherBrush(solidFraction: Float, color: Color, peak: Float = 1f): Brush {
    val f = solidFraction.coerceIn(0f, 0.98f)
    val span = 1f - f
    val stops = listOf(0f, 0.20f, 0.42f, 0.62f, 0.80f, 0.92f)
    val list = ArrayList<Pair<Float, Color>>(stops.size + 2)
    list += 0f to color.copy(alpha = color.alpha * peak)
    list += f to color.copy(alpha = color.alpha * peak)
    stops.forEach { t ->
        list += (f + span * t) to color.copy(alpha = color.alpha * peak * topFeatherAlpha(t))
    }
    list += 1f to color.copy(alpha = 0f)
    return Brush.verticalGradient(colorStops = list.toTypedArray())
}

/**
 * iOS 26 Liquid Glass 指示器形变：
 *   长按鼓起到官方 LiquidBottomTabs 的 pressedScale = 78/56 ≈ 1.39：
 *   56dp 胶囊长到 ~78dp，上下各超出 64dp 底栏约 7dp —— 透镜必须浮出底栏框，
 *   缩在框里就没有「玻璃透镜被捏起来」的手感。
 *   拖动速度越快横向拉伸越明显（液态形变），纵向轻微收窄。
 */
private fun pillScale(velocity: Float, lens: Float): Pair<Float, Float> {
    val base = 1f + 0.39f * lens.coerceIn(0f, 1f)
    val stretch = (velocity * 0.12f).coerceIn(-0.22f, 0.22f)
    val squash = (velocity * 0.05f).coerceIn(-0.10f, 0.10f)
    return (base / (1f - stretch)) to (base * (1f - squash))
}

/**
 * 底栏的一格图标（图标 + 文字）—— **镜像层和可见层共用这一份**。
 *
 * ★为什么必须抽出来共用：胶囊要折射图标，就得靠「镜像层录一份 → combined 采样」。
 *   两层只要内容或尺寸差一点，采样就整体错位（历史上表现为"胶囊只折射上半截"）。
 *   共用同一个 composable + 同一条 Modifier 前缀，从根上不可能再错位。
 * @param interactive 镜像层传 false：alpha=0 的节点照样能收触摸，绝不能挂点击/拖拽。
 * @param magnify 只在镜像层用：胶囊采样的是这一份，放大后看起来就像「图标被玻璃放大」。
 *                真玻璃不会把正中间的图案撕开（depth 折射带盖满全高试过，字会烂成彩虹），
 *                它给的是**整体放大 + 边缘弯折**，所以放大放在镜像层，不在胶囊上。
 */
@Composable
private fun RowScope.TabsItems(
    tabWDp: Dp,
    keys: List<String>,
    labels: List<String>,
    icons: List<TodoIcon>,
    idx: Int,
    dragging: Boolean,
    dragOverIdx: Int,
    onSelect: (String) -> Unit,
    magnify: Float = 1f,
    lens: Float = 0f
) {
    keys.forEachIndexed { i, key ->
        val active = i == idx
        // ★蓝色联动：未拖动时选中格蓝；拖动时**只**让经过的格子蓝。
        //   原来 `active || 经过` 会让旧页和新页同时蓝，Slide 中颜色乱。
        val highlighted = if (dragging) dragOverIdx == i else active
        // 拖动经过的格子用更亮的蓝，抵消胶囊 veil 的冲淡
        val tint = when {
            dragging && dragOverIdx == i -> Color(0xFF6366F1)
            highlighted -> AccentIndigo
            else -> Ink
        }
        // ★灵动：选中时图标弹一下+上浮（低阻尼 spring 回弹），同徒步小记
        val iconScale by animateFloatAsState(
            targetValue = if (active) 1.18f + 0.10f * lens else 1f,
            animationSpec = spring(0.45f, 780f), label = "tabIcon$i")
        val lift by animateFloatAsState(
            targetValue = if (active) -1.5f else 0f,
            animationSpec = spring(0.6f, 700f), label = "tabLift$i")
        Box(
            // ★这里绝不能挂 clickable：子级在 Main pass 先消费 down，会让父 Row 的
            //   detectDragGesturesAfterLongPress 永远收不到手势；点击统一由父 Row 处理
            Modifier.width(tabWDp).fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                modifier = if (magnify == 1f) Modifier else Modifier.graphicsLayer {
                    scaleX = magnify
                    scaleY = magnify
                }) {
                TodoIcon(icons[i], labels[i],
                    tint = tint,
                    modifier = Modifier.size(22.dp).graphicsLayer {
                        scaleX = iconScale; scaleY = iconScale
                        translationY = lift.dp.toPx()
                    })
                Spacer(Modifier.height(2.dp))
                Text(labels[i],
                    color = tint,
                    fontSize = Type.TINY, maxLines = 1, softWrap = false,
                    fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.graphicsLayer {
                        translationY = lift.dp.toPx() * 0.5f
                    })
            }
        }
    }
}

/**
 * 玻璃底栏（2026-12-04 定版：胶囊折射图标 + 文字）
 *
 * ── 四层结构（顺序不能动）────────────────────────────────────────
 *   ① 玻璃本体    liquidGlassSurface 采样页面，depth 真折射，自己不移动
 *   ② 图标文字    Row(padding 4dp) —— **可见的那一份**
 *   ③ 镜像层      Row(同一条 fillMaxSize().padding(pad)) + alpha(0) + layerBackdrop
 *                  内容与 ② 完全相同（共用 TabsItems），只录不给看
 *   ④ 选中胶囊    drawBackdrop(combined(页面, 镜像), Capsule) + lens
 *                  画在最后 = 盖在图标之上，胶囊里看到的就是**被折射的图标文字**
 *
 * ── 「胶囊只折射上半截」这个历史 bug 的根因（已修）────────────────
 * 镜像层当初照官方抄成 `height(barHeight - pad*2)` 贴在 Box 顶部 ⇒ 内容整体比
 * 可见层高 4dp。采样是逐像素对齐的，差 4dp 就整体错位，看着像只折到上半。
 * 现在镜像层与可见层**共用同一条 Modifier 前缀** `fillMaxSize().padding(pad)`，
 * 几何由构造保证一致，不存在"再调参数对齐"这回事。
 *
 * ★alpha(0) 必须写在 layerBackdrop **前面**（外层）：录进去的是内部那一层，
 *   外层 alpha 只管显示，不影响录制内容。顺序反了录出来就是全透明。
 * ★胶囊盖在图标之上是刻意的：胶囊采样的是 ③ 的镜像，画面里只有一份图标
 *   （被折射的那份），不会出现"清晰图标 + 折射重影"两层打架。
 */
@Composable
fun BottomBar(
    selected: String,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** ★卡片视图复用同一套 Liquid 底栏，只换菜单项；默认保持原四段筛选不变 */
    keys: List<String> = listOf("all", "pending", "overdue", "done"),
    labels: List<String> = listOf("全部", "未完成", "已逾期", "完成"),
    icons: List<TodoIcon> = listOf(TodoIcon.ALL, TodoIcon.PENDING, TodoIcon.OVERDUE, TodoIcon.DONE)
) {
    // 设置不塞进底栏（点格子弹窗很别扭），移到顶栏做成胶囊
    val lastIndex = keys.lastIndex
    val idx = keys.indexOf(selected).coerceAtLeast(0)
    val bd = LocalContentBackdrop.current
    val dark = LocalIsDark.current
    val density = LocalDensity.current
    val hapticView = LocalView.current
    val scope = rememberCoroutineScope()

    // 透镜采样源 = 页面（打底）+ 底栏玻璃本体；图标只画可见层一份，
    // 绝不会出现「清晰图标 + 折射图标」双影。
    val barBd = rememberLayerBackdrop()
    val pageBd = bd ?: remember { emptyBackdrop() }
    val pillBd = rememberCombinedBackdrop(pageBd, barBd)

    // ★iOS 26 Liquid Glass 悬浮胶囊：条高 64dp、pad 4dp ⇒ 指示器 56dp（圆角 28 = 真胶囊）
    val barHeight = 64.dp
    val pad = 4.dp

    val liveIdx by rememberUpdatedState(idx)
    val liveLast by rememberUpdatedState(lastIndex)
    val indicator = remember { Animatable(idx.toFloat()) }
    val lens = remember { Animatable(0f) }        // 0=浅色半透明填充，1=长按玻璃透镜
    val shapeVel = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    var dragOverIdx by remember { mutableStateOf(-1) }  // ★长按拖动经过的格子（蓝色联动）
    var smoothedVel by remember { mutableFloatStateOf(0f) }
    val velTracker = remember { VelocityTracker() }
    var lensJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    // 点击任意 tab：指示器始终用弹簧滑过去（有轻微过冲），绝不瞬间跳变。
    // 平时指示器只是浅色半透明填充，弹簧动画不触发 backdrop 重采样，开销极低。
    LaunchedEffect(idx) {
        if (!dragging && kotlin.math.abs(indicator.value - idx.toFloat()) > 0.01f) {
            indicator.animateTo(idx.toFloat(), spring(0.68f, 420f))
        }
    }

    Box(modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
        // 悬浮添加钮：浮在底栏上方右侧，独立玻璃圆钮
        Box(
            Modifier
                .align(Alignment.TopEnd)
                // 完全浮在底栏上方：-52(自身高) - 10(间隙)，底部离底栏顶还有 10dp，
                // 不再压住「完成」格。原 -30dp 有一半压在底栏上。
                .offset(y = (-62).dp)
                .zIndex(2f)
                .size(52.dp)
                // ★添加钮也用 Liquid 真折射玻璃（跟底栏同款），不再是自绘 pill
                .liquidGlassSurface(
                    backdrop = bd, corner = 26, refract = 8f, depth = true,
                    chromatic = false,
                    frost = if (dark) 0.08f else 0.06f,
                    veilAlpha = if (dark) 0.30f else 0.24f,
                    tint = if (dark) Color(0xFF8FA6DC) else Color(0xFFDCE6FF),
                    tintAlpha = 0.04f, topHighlight = true, showShadow = false,
                    edgeWidth = 0.3f,   // 细高光描边；edgeWidth=0 会让库跳过整个高光节点
                    innerRim = false
                )
                .safeClickable(onClickLabel = "添加待办", onClick = onAdd),
            contentAlignment = Alignment.Center
        ) {
            TodoIcon(TodoIcon.ADD, "添加",
                 tint = if (dark) Color(0xFFC7D2FE) else Color(0xFF4338CA),
                 modifier = Modifier.size(26.dp))
        }

        BoxWithConstraints(Modifier.fillMaxWidth().height(barHeight)) {
            val safeW = if (maxWidth.value.isFinite()) maxWidth else 0.dp
            // ★官方：tabWidth = (maxWidth - 8dp) / tabsCount（左右各 4dp padding）
            val tabWDp = ((safeW - pad * 2) / keys.size).coerceAtLeast(0.dp)
            val tabW = with(density) { tabWDp.toPx() }.coerceAtLeast(1f)
            val padPx = with(density) { pad.toPx() }
            // ★胶囊占满一格（tabWidth）：起点已经含 padPx，再减 pad 会整体偏左 4dp
            val pillWDp = tabWDp
            val pillHDp = (barHeight - pad * 2).coerceAtLeast(0.dp)

            // ① 悬浮胶囊底栏本体（iOS 26 Liquid Glass）：
            //   实时 backdrop blur + 轻微饱和度提升 + 顶部高光描边 + 柔和阴影，
            //   页面内容从底栏下方滚动穿过时真实透出；API<31 或软件渲染自动降级半透明纯色。
            val pillShape = remember { RoundedCornerShape(32.dp) }
            Box(Modifier.fillMaxSize()
                .shadow(14.dp, pillShape,
                    ambientColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.10f),
                    spotColor = Color.Black.copy(alpha = if (dark) 0.34f else 0.14f))
                .liquidGlassSurface(
                    backdrop = bd, corner = 32, refract = 8f, depth = true,
                    chromatic = false,
                    frost = 12f,
                    veilAlpha = 0.05f,
                    tint = if (dark) Color(0xFF9FB4E8) else Color(0xFFDCE6FF),
                    tintAlpha = 0.02f,
                    // 规格第 1 条：顶部一道高光描边；细边 + innerRim=false，不画硬白框
                    topHighlight = true,
                    showShadow = false,   // 阴影用外层 14dp 柔和投影，避免库 24dp 方形灰影
                    edgeWidth = 0.4f,
                    innerRim = false,
                    exported = barBd,
                    vibrancy = true
                ))

            // ③④ 选中项下方的胶囊指示器：平时浅色半透明填充，长按交叉淡入玻璃透镜。
            //   两层常驻、链结构不变（不出残影）；缩放与速度拉伸同步作用在两层上。
            // ★拖动期直接读同步 State（dragPos / smoothedVel），不经过协程调度：
            //   这和松手后的 Animatable 弹簧共用同一份坐标，避免「长按挪不动胶囊」。
            val indicatorOffset = Modifier.offset {
                IntOffset(((if (dragging) dragPos else indicator.value) * tabW + padPx).roundToInt(),
                    padPx.roundToInt())
            }
            val indicatorScale: GraphicsLayerScope.() -> Unit = {
                val vel = if (dragging) smoothedVel else shapeVel.value
                val s = pillScale(vel, lens.value)
                scaleX = s.first
                scaleY = s.second
            }
            // ③ 平时：浅色半透明填充 + 顶部一道亮边高光（纯 Canvas，零离屏层）
            Box(indicatorOffset
                .width(pillWDp).height(pillHDp)
                .graphicsLayer {
                    alpha = 1f - lens.value
                    indicatorScale()
                }
                .drawWithContent {
                    val w = size.width
                    val h = size.height
                    if (w > 0.5f && h > 0.5f) {
                        val cr = androidx.compose.ui.geometry.CornerRadius(h / 2f, h / 2f)
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (dark) 0.18f else 0.44f),
                                0.55f to Color.White.copy(alpha = if (dark) 0.10f else 0.26f),
                                1f to Color.White.copy(alpha = if (dark) 0.13f else 0.32f)
                            ), cornerRadius = cr
                        )
                        // ★去白框：不再画 1dp 白色描边，平时指示器只保留浅色半透明填充
                    }
                    drawContent()
                })
            // ④ 长按：填充变透明，玻璃透镜（边缘折射 + 亮边高光）随 lens 淡入
            Box(indicatorOffset
                .width(pillWDp).height(pillHDp)
                .graphicsLayer { alpha = lens.value }
                .liquidGlassSurface(
                    backdrop = pillBd,
                    corner = 28,
                    refract = 10f,
                    refractAmount = 3.5f,
                    chromatic = false,
                    depth = false,
                    frost = 0f,
                    veilAlpha = 0f,
                    tint = if (dark) Color(0xFF8FA6DC) else Color(0xFFE3EBFF),
                    tintAlpha = 0f,
                    // 规格第 3 条：玻璃透镜边缘有折射感 + 亮边高光；细高光边而非 1dp 白框
                    topHighlight = true,
                    showShadow = false,
                    edgeWidth = 0.4f,
                    innerRim = false,
                    layerBlock = indicatorScale
                ))

            // ⑤ 图标文字（可见的那一份）—— 画在指示器之上，长按透镜时图标轻微放大
            //   内容区 = 64dp 高 - 上下各 4dp ⇒ 56dp，与胶囊同高同 y，图标正好居中。
            Row(Modifier.fillMaxSize().padding(pad)
                .semantics { testTag = "bottom_tabs" }
                // 外层：点按切换（长按拖动时内层消费了位移，不会补发点击）
                .pointerInput(tabW) {
                    detectTapGestures { offset ->
                        if (lens.value < 0.05f) {
                            val i = (offset.x / tabW).toInt().coerceIn(0, liveLast)
                            onSelect(keys[i])
                        }
                    }
                }
                // 内层：先收到未消费 down，长按后拖动指示器
                .pointerInput(tabW) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { startOffset ->
                        // ★「拖这里、动那里」的根因：原来 dragPos = indicator.value（旧选中格），
                        //   长按第 3 格时胶囊却从第 1 格出发，手指怎么拖都像在拽远处的胶囊。
                        //   现在长按生效瞬间直接把胶囊吸到手指所在的那一格，之后 1:1 跟手。
                        val startIdx = (startOffset.x / tabW).coerceIn(0f, liveLast.toFloat())
                        SafeTap.tap(hapticView)
                        dragging = true
                        dragPos = startIdx
                        velTracker.resetTracking(); smoothedVel = 0f
                        lensJob?.cancel()
                        lensJob = scope.launch { lens.animateTo(1f, spring(0.72f, 520f)) }
                        dragOverIdx = startIdx.roundToInt().coerceIn(0, liveLast)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        val prevIdx = dragPos.roundToInt().coerceIn(0, liveLast)
                        // ★1:1 跟手，只在经过格心 ±0.12 格时给极轻的吸附感（不再像原来
                        //   每帧 0.08 全程往回拽那样「很难拖动」），配合过格触觉反馈。
                        dragPos = (dragPos + amount.x / tabW).coerceIn(0f, liveLast.toFloat())
                        val nearest = dragPos.roundToInt().toFloat()
                        if (kotlin.math.abs(dragPos - nearest) < 0.12f) {
                            dragPos += (nearest - dragPos) * 0.10f
                        }
                        try {
                            velTracker.addPosition(change.uptimeMillis, Offset(dragPos, 0f))
                            val raw = velTracker.calculateVelocity().x / liveLast.coerceAtLeast(1).toFloat()
                            smoothedVel += (raw - smoothedVel) * 0.30f
                        } catch (t: Throwable) { smoothedVel = 0f }
                        // 经过每个 tab 给一次轻触觉反馈
                        val newIdx = dragPos.roundToInt().coerceIn(0, liveLast)
                        if (newIdx != prevIdx) {
                            SafeTap.tap(hapticView)
                            dragOverIdx = newIdx
                        }
                    },
                    onDragEnd = {
                        val ni = dragPos.roundToInt().coerceIn(0, liveLast)
                        // ★同步先退出 dragging：让 indicatorOffset 立刻切到 Animatable，
                        //   否则协程调度前读到的是旧 dragPos，松手会跳一下。
                        dragging = false
                        dragOverIdx = -1
                        lensJob?.cancel()
                        scope.launch {
                            shapeVel.snapTo(smoothedVel)
                            indicator.snapTo(dragPos)
                            kotlinx.coroutines.joinAll(
                                launch { lens.animateTo(0f, spring(0.68f, 420f)) },
                                launch { shapeVel.animateTo(0f, spring(1f, 300f, 0.001f)) },
                                launch { indicator.animateTo(ni.toFloat(), spring(0.62f, 420f)) }
                            )
                        }
                        if (ni != liveIdx) onSelect(keys[ni])
                    },
                    onDragCancel = {
                        dragging = false
                        dragOverIdx = -1
                        lensJob?.cancel()
                        scope.launch {
                            shapeVel.snapTo(smoothedVel)
                            indicator.snapTo(dragPos)
                            kotlinx.coroutines.joinAll(
                                launch { lens.animateTo(0f, spring(0.68f, 420f)) },
                                launch { shapeVel.animateTo(0f, spring(1f, 300f, 0.001f)) },
                                launch { indicator.animateTo(liveIdx.toFloat(), spring(0.68f, 420f)) }
                            )
                        }
                    }
                )
            }) {
                TabsItems(
                    tabWDp = tabWDp, keys = keys, labels = labels, icons = icons,
                    idx = idx, dragging = dragging, dragOverIdx = dragOverIdx,
                    onSelect = onSelect,
                    lens = lens.value
                )
            }

        }
    }
}

/**
 * 内容层：卡片采样 bgBackdrop（由上层 CompositionLocal 提供），不采样内容层。
 *
 * ★不给顶栏/底栏留固定的 top/bottom padding：它们是浮层，内容本就该能滚到下面。
 *  上一版 padding(top=84, bottom=92) + statusBarsPadding 双份留白，屏幕下半截整片空着。
 *  这里只给 statusBarsPadding + 顶栏实际高度(52+22=74) + 一点呼吸空间。
 */
