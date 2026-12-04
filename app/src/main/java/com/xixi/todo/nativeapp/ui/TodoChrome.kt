package com.xixi.todo.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xixi.todo.nativeapp.data.Todo
import com.xixi.todo.nativeapp.ui.liquid.LocalContentBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.xixi.todo.nativeapp.ui.liquid.glassBar
import com.xixi.todo.nativeapp.ui.liquid.glassPill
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
                try { blur(radius = 22.dp.toPx()) } catch (t: Throwable) {}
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
fun TopBar(title: String, count: Int, isDark: Boolean, onToggleTheme: () -> Unit,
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

    // 22dp 高斯模糊：把滚到玻璃底下的内容"化掉"。真机驱动创建 RenderEffect 偶尔抛，兜住。
    // ★低版本 / 软件渲染（gpuEffectsUsable=false）自动跳过这层，只留羽化膜，绝不崩。
    val blurEffects: BackdropEffectScope.() -> Unit = remember {
        {
            try {
                blur(radius = 22.dp.toPx())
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
            Box(
                Modifier.height(28.dp).glassStatic(corner = Radii.PILL, veil = 0.35f, flat = true)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("未完成 $count", color = InkSecondary, fontSize = Type.CAPTION)
            }
            Spacer(Modifier.width(6.dp))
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
 * 底栏：筛选 5 格 + 添加/设置。
 * ★按钮放在独立的右侧区域，不用 CenterEnd 叠在筛选 Row 上 ——
 *  上一版那样会把最后一格「完成」整个盖住，点不到。
 */
/**
 * 玻璃底栏 —— 按徒步小记验证过 143 版的结构重做：
 *
 *   BoxWithConstraints
 *   ├─ ① 玻璃底栏本体（唯一离屏层，自己不动）
 *   ├─ ② 选中胶囊（独立兄弟节点，glassPill 自绘，滑动不残留方块）
 *   ├─ ③ 5 个标签文字（最上层，永不被胶囊挡）
 *   └─ ④ 添加按钮（玻璃圆钮，不走实色 FAB）
 *
 * ★三者必须是兄弟：胶囊嵌进底栏离屏层会在移动时留下旧位置的方块残影。
 */
/**
 * 拖动速度 → 胶囊形变 —— 1:1 用徒步小记校准后的 pillScale：
 *   按住放大到 1.39 倍，速度形变 stretch ±12% / squash ±5%（用户来回校准过四轮的量级）。
 */
private fun pillScale(velocity: Float, press: Float): Pair<Float, Float> {
    val base = 1f + 0.39f * press.coerceIn(0f, 1f)
    val stretch = (velocity * 0.09f).coerceIn(-0.12f, 0.12f)
    val squash = (velocity * 0.035f).coerceIn(-0.05f, 0.05f)
    return (base / (1f - stretch)) to (base * (1f - squash))
}

/**
 * 完整玻璃底栏 —— 1:1 搬徒步小记验证过 143 版的 GlassBottomBar 结构：
 *
 *   BoxWithConstraints
 *   ├─ ① 玻璃本体（唯一离屏层，depth 真折射，自己不动）
 *   ├─ ② 面板微移层（拖动时整条跟手挪最多 4dp）
 *   ├─ ③ 选中胶囊（独立兄弟节点，glassPill 自绘，跟手滑 + 速度形变）
 *   ├─ ④ 5 个标签（最上层，永不被胶囊挡，按住可直接拖动切换）
 *   └─ ⑤ 添加按钮（玻璃圆钮，与底栏同一水平）
 *
 * ★③ 绝不嵌进 ① 的离屏层：库里离屏图层不会因子节点移动自动失效，
 *  嵌进去会在旧位置和新位置各留一块方块（徒步小记踩过五轮才定这个结构）。
 */
/**
 * 完整底栏（对齐徒步小记 143 版的 GlassBottomBar）：
 *  4 格【图标 + 文字】—— 全部 / 今天 / 完成 / 设置，选中胶囊跟手滑；
 *  添加做成独立的悬浮玻璃圆钮，浮在底栏上方右侧（Material FAB 习惯，一眼知道是新建）。
 *
 *  画序（全是兄弟节点，绝不嵌套，避免离屏层残影方块）：
 *   ① 玻璃本体（depth 真折射）
 *   ② 选中胶囊（独立，滑动 + 速度形变）
 *   ③ 4 格图标文字（最上层，可点可拖）
 */
@Composable
fun BottomBar(
    selected: String,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 3 格纯筛选：设置不塞进底栏（点格子弹窗很别扭），移到顶栏做成胶囊
    val keys = listOf("all", "pending", "overdue", "done")
    val labels = listOf("全部", "未完成", "已逾期", "完成")
    val icons = listOf(TodoIcon.ALL, TodoIcon.PENDING, TodoIcon.OVERDUE, TodoIcon.DONE)
    val lastIndex = keys.lastIndex
    val idx = keys.indexOf(selected).coerceAtLeast(0)
    val bd = LocalContentBackdrop.current
    val dark = LocalIsDark.current
    val density = LocalDensity.current
    val hapticView = LocalView.current
    val scope = rememberCoroutineScope()
    // ★官方 LiquidBottomTabs 做法：图标文字录进独立 backdrop，胶囊采样
    //   rememberCombinedBackdrop(页面内容, 图标文字) → 图标文字被真实折射
    val tabsBackdrop = rememberLayerBackdrop()
    val pageBd = bd ?: rememberLayerBackdrop()
    val combinedBd = rememberCombinedBackdrop(pageBd, tabsBackdrop)

    // ★官方 LiquidBottomTabs 尺寸：条高 64dp、pad 4dp ⇒ 胶囊 56dp。
    //   2026-12-04 曾加到 76dp，但胶囊用固定圆角 26dp ⇒ 变成长方形，已回退。
    val barHeight = 64.dp
    val pad = 4.dp

    val liveIdx by rememberUpdatedState(idx)
    val liveLast by rememberUpdatedState(lastIndex)
    val indicator = remember { Animatable(idx.toFloat()) }
    val panelShift = remember { Animatable(0f) }
    val shapeVel = remember { Animatable(0f) }
    // ★拖拽期只保留一个协程 job：新事件取消旧的，避免每帧堆积多个 snap 协程
    var dragJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    var dragOverIdx by remember { mutableStateOf(-1) }  // ★长按拖动经过的格子（蓝色联动）
    var smoothedVel by remember { mutableFloatStateOf(0f) }
    val velTracker = remember { VelocityTracker() }

    LaunchedEffect(idx) {
        if (!dragging) indicator.animateTo(idx.toFloat(), spring(0.62f, 420f))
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
                    backdrop = bd, corner = 26, refract = 12f, depth = true,
                    frost = if (dark) 0.08f else 0.06f,
                    veilAlpha = if (dark) 0.30f else 0.24f,
                    tint = if (dark) Color(0xFF8FA6DC) else Color(0xFFDCE6FF),
                    tintAlpha = 0.04f, topHighlight = true, showShadow = false,
                    edgeWidth = 0.4f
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
            // ★官方：胶囊在 padding(4dp) 坐标系里占满一格(tabWidth)，
            //   不再额外内缩 pad —— 否则胶囊中心偏左 4dp，图标看着不居中。
            val pillWDp = tabWDp
            val pillHDp = (barHeight - pad * 2).coerceAtLeast(0.dp)
            val maxPanelShift = with(density) { 4.dp.toPx() }
            val panelFraction = if (safeW.value > 0f) (panelShift.value / (safeW.value * density.density)).coerceIn(-1f, 1f) else 0f
            val panelOffset = maxPanelShift * kotlin.math.sign(panelFraction) *
                androidx.compose.animation.core.EaseOut.transform(kotlin.math.abs(panelFraction))

            // ① 玻璃本体
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = panelOffset }
                .liquidGlassSurface(
                    backdrop = bd, corner = 26, refract = 22f, depth = true,
                    frost = if (dark) 0.08f else 0.06f, veilAlpha = 0f,
                    tint = if (dark) Color(0xFF9FB4E8) else Color(0xFFDCE6FF),
                    tintAlpha = 0.015f, topHighlight = true,
                    showShadow = false, edgeWidth = 0.42f
                ))

            // 按压进度：图标和胶囊都要用，提到这里共享（否则图标块访问不到胶囊块里的定义）
            val pressProgress by animateFloatAsState(
                targetValue = if (dragging) 1f else 0f,
                animationSpec = spring(0.60f, 250f), label = "pillPress")

            // ★官方 LiquidBottomTabs 的隐藏镜像层：把图标文字录进 tabsBackdrop，
            //   自身 alpha=0 不可见（真正显示的图标在下面③）。胶囊采样 combined backdrop
            //   时就能真实折射这些图标文字 —— 这才是液态玻璃，不是形变模拟。
            // ★官方第 195-228 行：镜像层自己也画一层 drawBackdrop + lens，
            //   再 .layerBackdrop(tabsBackdrop) 把「带玻璃的图标」录进去。
            //   上一版只录裸图标，胶囊 lens 折射的是裸图标 ⇒ 几乎看不出弯折。
            val mirrorEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = remember(dark) {
                {
                    // ★★真凶：原来恒定 lens(10dp,10dp)，静止时也在扭曲图标文字并录进
                    //   backdrop，胶囊采样到的是歪的字。官方是 lens(... * pressProgress)，
                    //   静止 p=0 完全不折射。同 TopBar 用 try 兜住 RenderEffect 异常。
                    val p = pressProgress
                    try {
                        vibrancy()
                        // ★官方镜像层 blur 8dp 是**常驻**的（不受 progress 控制）。
                        //   它把图标文字扩散到整个镜像层高度，胶囊采样时才有完整字形可折射。
                        //   之前 2dp*p 太小 ⇒ 折射只看到图标上半，文字没参与。
                        //   ★这是隐藏层(alpha=0)，blur 不会糊可见文字。
                        blur(8f.dp.toPx())
                        if (p > 0.01f) lens(24f.dp.toPx() * p, 24f.dp.toPx() * p)
                    } catch (t: Throwable) { /* 降级：不折射也不崩 */ }
                }
            }
            // ★低版本/软件渲染直接跳过整层，只留可见图标（不闪退）
            if (com.xixi.todo.nativeapp.ui.liquid.LiquidGlass.gpuEffectsUsable && bd != null) {
            Row(
                // ★★真凶：镜像层必须和实体图标层**同一坐标系**。
                //   抄官方的 height(barHeight-pad)+padding(pad) 在官方(64dp条/pad4)成立，
                //   我们这边条高62dp/pad6 → 镜像中心上移3dp、右移6dp，折射就"歪"。
                //   改成 fillMaxSize() 与实体层③完全重合，去掉 padding 和 panelOffset。
                Modifier.fillMaxWidth()
                    .height(barHeight - pad * 2)
                    .padding(horizontal = pad)
                    // ★镜像层 y 要等于胶囊 y(padPx)，否则镜像底边露出来变成一条横线
                    .offset { IntOffset(0, padPx.roundToInt()) }
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer { translationX = panelOffset }
                    .drawBackdrop(
                        backdrop = pageBd,
                        shape = { androidx.compose.foundation.shape.RoundedCornerShape(50) },
                        effects = mirrorEffects,
                        onDrawSurface = { drawRect(if (dark) Color(0xFF121212).copy(0.4f) else Color(0xFFFAFAFA).copy(0.4f)) }
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                keys.forEachIndexed { i, key ->
                    Box(Modifier.width(tabWDp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // ★官方用 accentColor 染色：白图标在白玻璃上没对比，
                            //   录进 backdrop 后折射出来几乎看不见。改靛蓝才有明显弯折。
                            TodoIcon(icons[i], null, tint = AccentIndigo,
                                modifier = Modifier.size(22.dp))
                            Spacer(Modifier.height(2.dp))
                            // ★必须与可见图标层完全同布局（字号/行高/间距），
                            //   否则镜像和实体的图文位置错开 ⇒ 折射看着"歪"。
                            Text(labels[i], color = AccentIndigo,
                                fontSize = Type.TINY, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            } // if (gpuEffectsUsable)

            // ③ 图标 + 文字 + 拖动切换
            // ★官方：镜像层与 content 都 padding(4dp)，同坐标系才不会折射错位
            Row(Modifier.fillMaxSize().padding(horizontal = pad).pointerInput(tabW) {
                detectDragGestures(
                    onDragStart = {
                        // ★按压震动默认开：统一走 SafeTap（尊重「震动反馈」开关，默认 true），
                        //  不在事件入口硬编码 CLOCK_TICK，避免关了开关还震。
                        SafeTap.tap(hapticView)
                        dragPos = indicator.value
                        velTracker.resetTracking(); smoothedVel = 0f
                        dragJob?.cancel()
                        dragJob = scope.launch { shapeVel.snapTo(0f) }
                        // ★拖动第一帧就要把当前格点亮：原来 dragOverIdx 初始是 -1，
                        //   从按下到第一次 onDrag 之间所有格子只剩 active 蓝，
                        //   看着像"滑动时当前页按钮颜色没了"。
                        dragOverIdx = dragPos.roundToInt().coerceIn(0, liveLast)
                        dragging = true
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dragPos = (dragPos + amount.x / tabW).coerceIn(0f, liveLast.toFloat())
                        // ★合并成一个协程并取消上一个：原来每个 drag 事件 launch 3 个协程，
                        //   高频滑动时协程调度和取消的比重比形变本身还大。
                        dragJob?.cancel()
                        dragJob = scope.launch {
                            indicator.snapTo(dragPos)
                            shapeVel.snapTo(smoothedVel)
                            panelShift.snapTo(panelShift.value + amount.x)
                        }
                        // ★经过的格子即时变蓝
                        val newIdx = dragPos.roundToInt().coerceIn(0, liveLast)
                        if (newIdx != dragOverIdx) dragOverIdx = newIdx
                        try {
                            velTracker.addPosition(change.uptimeMillis, Offset(dragPos, 0f))
                            val raw = velTracker.calculateVelocity().x / liveLast.coerceAtLeast(1).toFloat()
                            smoothedVel += (raw - smoothedVel) * 0.30f
                        } catch (t: Throwable) { smoothedVel = 0f }
                    },
                    onDragEnd = {
                        dragging = false
                        dragOverIdx = -1
                        val ni = dragPos.roundToInt().coerceIn(0, liveLast)
                        if (ni != liveIdx) onSelect(keys[ni])
                        else scope.launch { indicator.animateTo(ni.toFloat(), spring(0.62f, 420f)) }
                        // ★合并成一个协程：三条 spring 并发 launch 会互相抢调度，
                        //   在 layer 阶段读同一个 Animatable 时还可能导致同帧值不一致。
                        dragJob?.cancel()
                        dragJob = scope.launch {
                            kotlinx.coroutines.joinAll(
                                launch { shapeVel.animateTo(0f, spring(1f, 240f, 0.001f)) },
                                launch { panelShift.animateTo(0f, spring(1f, 300f, 0.5f)) }
                            )
                        }
                    },
                    onDragCancel = {
                        dragging = false
                        dragOverIdx = -1
                        dragJob?.cancel()
                        dragJob = scope.launch {
                            kotlinx.coroutines.joinAll(
                                launch { indicator.animateTo(liveIdx.toFloat(), spring(0.8f, 400f)) },
                                launch { shapeVel.animateTo(0f, spring(1f, 240f, 0.001f)) },
                                launch { panelShift.animateTo(0f, spring(1f, 300f, 0.5f)) }
                            )
                        }
                    }
                )
            }) {
                keys.forEachIndexed { i, key ->
                    val active = i == idx
                    // ★蓝色联动：未拖动时选中格蓝；拖动时**只**让经过的格子蓝。
                    //   原来 `active || 经过` 会让旧页和新页同时蓝，Slide 中颜色乱。
                    val highlighted = if (dragging) dragOverIdx == i else active
                    // 拖动经过的格子用更亮的蓝，抵消胶囊 veil 的冲淡
                    val tint = when {
                        dragging && dragOverIdx == i -> Color(0xFF6366F1)   // 更亮的靛，抵消胶囊 veil
                        highlighted -> AccentIndigo
                        else -> com.xixi.todo.nativeapp.ui.theme.Ink
                    }
                    // ★灵动：选中时图标弹一下+上浮（低阻尼 spring 回弹），同徒步小记
                    val iconScale by animateFloatAsState(
                        targetValue = if (active) 1.18f else 1f,
                        animationSpec = spring(0.45f, 780f), label = "tabIcon$i")
                    val lift by animateFloatAsState(
                        targetValue = if (active) -1.5f else 0f,
                        animationSpec = spring(0.6f, 700f), label = "tabLift$i")
                    Box(
                        Modifier.width(tabWDp).fillMaxHeight().safeClickable { onSelect(key) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
            // ② 选中胶囊 —— 与底栏本体同款 Liquid 真折射（拖动中也保持）
            // ★用户 2026-12-02 要求：长按底栏滑动时胶囊也要有 liquid 效果。
            //   原来用 glassPill()（纯 Canvas 自绘渐变/高光，不采样 backdrop）⇒ 拖动时
            //   只是一块静态亮片，没有折射。改成 liquidGlassSurface(depth=true) 采样
            //   contentBackdrop，玻璃会随底下的内容真实弯折。Liquid 四文件一行未动。
            // ★形变层保持在 graphicsLayer 常驻（链结构不变），不嵌进底栏离屏层 ⇒ 不出残影。
            Box(Modifier
                .offset {
                    IntOffset(
                        // ★BoxWithConstraints 无 padding，胶囊 offset 要自己加 padPx
                        //   才能和 padding(4dp) 的镜像层/图标层对齐。
                        (indicator.value * tabW + padPx).roundToInt(),
                        padPx.roundToInt()
                    )
                }
                .width(pillWDp).height(pillHDp)
                .graphicsLayer {
                    val s = pillScale(shapeVel.value, pressProgress)
                    scaleX = s.first
                    scaleY = s.second
                    translationY = -1.dp.toPx() * pressProgress
                }
                // ★★用户 2026-12-03 最终要求：「正常字图标清晰；按住拖动时中间不折射、
                //   两边折射字和图标」—— 这正是官方 LiquidBottomTabs 的 lens 配方：
                //   lens(10dp * progress, 14dp * progress)，静止 progress=0 完全不折射，
                //   按下后只有边缘一带弯（中间平），真玻璃厚边薄中间。
                //   liquidGlassSurface 的 refract 是固定值做不到 progress 驱动，这里用底层 API。
                .drawBackdrop(
                    backdrop = combinedBd,
                    // ★官方用 Capsule()；这里没 kyant-shapes 依赖，用超大圆角 50dp
                    //   自动钳制成完美胶囊（半径 ≥ 高度一半）。26dp 在高胶囊上就是长方形。
                    shape = { androidx.compose.foundation.shape.RoundedCornerShape(50.dp) },
                    effects = {
                        // ★静止也要有液态玻璃质感：固定 vibrancy + 模糊（只对这一个胶囊生效）
                        //   之前把 effects 全绑 pressProgress，静止时三层全关 ⇒ 直接透到页面，很丑。
                        val p = pressProgress
                        try {
                            vibrancy()
                            // ★不能 blur：胶囊画在图标上层，blur 会把图标文字整个糊成色块
                            //   （真机截图证实）。玻璃质感靠常驻高光 + veil 底色表达。
                            // ★官方胶囊原配方：lens(10dp*p, 14dp*p, chromaticAberration=true)
                            //   镜像层是 24/24 —— 两层比例本就不同，这是官方设计，不是 bug。
                            if (p > 0.01f) lens(10f.dp.toPx() * p, 14f.dp.toPx() * p,
                                chromaticAberration = true)
                        } catch (t: Throwable) { /* 降级：不折射也不崩 */ }
                    },
                    highlight = {
                        // 常驻一点高光，静止也看得出是玻璃；按住时更亮
                        com.kyant.backdrop.highlight.Highlight.Default.copy(
                            alpha = 0.28f + 0.5f * pressProgress)
                    },
                    onDrawSurface = {
                        // 静止就有玻璃底色（不透明到页面），但 veil 有上限不糊字
                        drawRect((if (dark) Color(0xFF9FB4E8) else Color(0xFFDCE6FF))
                            .copy(alpha = (if (dark) 0.16f else 0.14f) + 0.05f * pressProgress))
                    }
                ))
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
