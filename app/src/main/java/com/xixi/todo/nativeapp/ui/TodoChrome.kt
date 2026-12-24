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
 * 拖动速度 → 胶囊形变（徒步小记校准过的量级）：
 *   速度给 stretch ±12% / squash ±5%，按压给整体鼓起。
 *
 * ★鼓起幅度 2026-12-07 按用户要求恢复到官方 1.39（v1.0.3.8 起曾被收到 1.06）：
 *   官方 LiquidBottomTabs 的 pressedScale = 78/56 ≈ 1.39，按下去胶囊明显鼓起。
 *   1.39 会让 56dp 胶囊长到 ~78dp、鼓出 64dp 底栏上下各 7dp ——
 *   这是官方的手感，用户明确要回这个幅度。
 */
private fun pillScale(velocity: Float, press: Float): Pair<Float, Float> {
    val base = 1f + 0.39f * press.coerceIn(0f, 1f)
    val stretch = (velocity * 0.09f).coerceIn(-0.12f, 0.12f)
    val squash = (velocity * 0.035f).coerceIn(-0.05f, 0.05f)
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
    interactive: Boolean,
    onSelect: (String) -> Unit,
    magnify: Float = 1f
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
            targetValue = if (active) 1.18f else 1f,
            animationSpec = spring(0.45f, 780f), label = "tabIcon$i")
        val lift by animateFloatAsState(
            targetValue = if (active) -1.5f else 0f,
            animationSpec = spring(0.6f, 700f), label = "tabLift$i")
        Box(
            Modifier.width(tabWDp).fillMaxHeight()
                .then(
                    if (interactive) Modifier.safeClickable { onSelect(key) }
                    else Modifier
                ),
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

    // ★胶囊的采样源 = 页面（打底）+ 底栏玻璃本体 + 镜像图标。
    //
    //   ① pageBd 在最底下：它铺满全屏，胶囊往外采样时不会采到"空气"。
    //   ② barBd 是**底栏玻璃画完之后的整块结果**（含 22dp 折射、白膜、内壁反光）。
    //      不叠它就会出用户 2026-12-04 报的那个 bug：
    //      「胶囊透过按钮直接透到底栏外面去了，按钮下的底栏 liquid 效果没了」——
    //      因为胶囊整块盖在底栏上，自己却只采样裸页面，等于在玻璃上凿了个洞，
    //      洞里的画面没弯折、没膜、没边光，跟旁边那条玻璃完全接不上。
    //      叠上 barBd 之后，胶囊内部 = 底栏玻璃在这一格的样子，再把图标盖上去。
    //   ③ tabsBd 镜像图标放最后，压在玻璃之上。
    //
    //   ★顺序必须是 page → bar → tabs：combined 是按序往上叠的，
    //     bar 在底栏矩形内是不透明像素（能盖住 page），越界那圈是透明（露出 page），
    //     所以胶囊边缘往外多采的那 14dp 不会出现黑边/空边。
    val tabsBd = rememberLayerBackdrop()
    val barBd = rememberLayerBackdrop()
    val pageBd = bd ?: remember { emptyBackdrop() }
    val pillBd = rememberCombinedBackdrop(pageBd, barBd, tabsBd)

    // ★官方 LiquidBottomTabs 尺寸：条高 64dp、pad 4dp ⇒ 胶囊 56dp（圆角 28 = 真胶囊）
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

    // ★2026-12-25 切页卡顿根因：点击切 tab 时胶囊用 420 刚度的弹簧游动 ~350ms，
    //   而胶囊每帧都要对 combinedBackdrop(page+bar+tabs) 重新做 AGSL 折射采样
    //   —— 三层合成 + 全屏页面采样在每帧重算，正是「切页卡一下」的主体。
    //   改为点击切页直接 snap 到位（只重算 1 帧）；拖拽松手仍保留跟手弹性。
    LaunchedEffect(idx) {
        if (!dragging) indicator.snapTo(idx.toFloat())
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
                    edgeWidth = 0.4f,
                    innerRim = false   // ★去白边：添加钮也不画那圈自绘描边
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
            val maxPanelShift = with(density) { 4.dp.toPx() }
            val panelFraction = if (safeW.value > 0f) (panelShift.value / (safeW.value * density.density)).coerceIn(-1f, 1f) else 0f
            val panelOffset = maxPanelShift * kotlin.math.sign(panelFraction) *
                androidx.compose.animation.core.EaseOut.transform(kotlin.math.abs(panelFraction))

            // ① 玻璃本体（唯一离屏层；它自己不动，所以不会留残影）
            //   ★exported = barBd：让这块玻璃把自己的合成结果导出一份给胶囊采样。
            //     必须走库的 exported 通道，不能在外面套 .layerBackdrop(barBd)。
            //     实测（2026-12-04）：layerBackdrop 套在 drawBackdrop 外面录到的是空图层
            //     （drawBackdrop 自己就有一层离屏，录不进外层 GraphicsLayer），
            //     胶囊采样结果跟不带 barBd 一模一样 —— 就是用户看到的"挖洞"。
            Box(Modifier.fillMaxSize()
                .graphicsLayer { translationX = panelOffset }
                .liquidGlassSurface(
                    backdrop = bd, corner = 26, refract = 10f, depth = true,
                    // ★2026-12-25 真机截图：滚动大量文字时底栏出现彩虹条纹（色散），关掉色散
                    chromatic = false,
                    // ★2026-12-07 用户要求去掉底栏磨砂：frost=0 让效果链完全跳过 blur，
                    //   底栏只剩真折射 + vibrancy 增艳，背后画面不再被糊成雾。
                    //   frost<=0 时 LiquidGlass 不调 blur（胶囊早已是 0f）。
                    frost = 0f, veilAlpha = 0f,
                    tint = if (dark) Color(0xFF9FB4E8) else Color(0xFFDCE6FF),
                    tintAlpha = 0.015f,
                    // ★2026-12-07 用户要求去掉白框：关掉整个 Highlight 节点
                    //   （topHighlight=false + edgeWidth=0，库直接 drawContent 跳过），
                    //   再配 innerRim=false 去掉自绘的那圈描边 —— 底栏边缘不再套白框。
                    //   注意：斜向高光与白边是同一个 Highlight，会一起消失。
                    topHighlight = false, showShadow = false, edgeWidth = 0f,
                    innerRim = false,   // ★去白边：跳过内壁那两道自绘描边
                    exported = barBd,
                    // ★2026-12-25 真机截图：文字滚动时底栏出现彩虹条纹，关掉 vibrancy 增艳（视觉差异极小）
                    vibrancy = false
                ))

            // ★2026-12-08 双击底栏回弹（徒步小记同款）：短按/双击也让胶囊鼓起再弹回。
            //   原来 pressProgress 只由 dragging 驱动 —— 短按和连点两下完全不触发，
            //   所以用户「没压扁」。照徒步小记在 Row 上用最底层 awaitPointerEvent(Initial)
            //   独立检测"手指在不在"，不消费事件，跟 detectDragGestures / clickable 不打架。
            var pointerDown by remember { mutableStateOf(false) }
            // 按压进度：连续值，胶囊据此平滑鼓起。
            // ★2026-12-25：原来 0.38/620 过软，按下+抬起合计 ~500ms 每帧重采样三层 backdrop，
            //   换成 0.72/1250（约 130ms 到位、保留轻微回弹），切页手感明显变轻快。
            val pressProgress by animateFloatAsState(
                targetValue = if (dragging || pointerDown) 1f else 0f,
                animationSpec = spring(0.72f, 1250f), label = "pillPress")

            // ② 图标文字（可见的那一份）—— 必须先画，胶囊（④）画在它上面
            //   内容区 = 64dp 高 - 上下各 4dp ⇒ 56dp，与胶囊同高同 y，图标正好居中。
            Row(Modifier.fillMaxSize().padding(pad)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(
                                androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            pointerDown = e.changes.any { it.pressed }
                        }
                    }
                }
                .pointerInput(tabW) {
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
                TabsItems(
                    tabWDp = tabWDp, keys = keys, labels = labels, icons = icons,
                    idx = idx, dragging = dragging, dragOverIdx = dragOverIdx,
                    interactive = true, onSelect = onSelect
                )
            }

            // ③ 镜像层：录一份完全相同的图标给胶囊采样（alpha=0，画了看不见）
            //   ★Modifier 前缀必须与 ② 一模一样（fillMaxSize().padding(pad)）：
            //     差 1dp，采样就整体错位 —— 这正是当年「只折射上半截」的根因。
            //   ★alpha(0f) 必须在 layerBackdrop 之前（外层），否则录进去的内容也是透明的。
            Row(Modifier.fillMaxSize().padding(pad)
                .alpha(0f)
                .layerBackdrop(tabsBd)) {
                TabsItems(
                    tabWDp = tabWDp, keys = keys, labels = labels, icons = icons,
                    idx = idx, dragging = dragging, dragOverIdx = dragOverIdx,
                    interactive = false, onSelect = onSelect,
                    // 放大 8%：胶囊采样这一份 ⇒ 胶囊里的图标文字比外面大一号，
                    // 看上去就是"被玻璃放大了一档"，而不是"贴在玻璃上"。
                    magnify = 1.15f
                )
            }

            // ④ 选中胶囊 —— 盖在图标之上，采样「页面 + 镜像图标」
            //   所以胶囊里看到的就是被折射的图标和文字（官方 LiquidBottomTabs 同款）。
            //   跟手滑 + 速度形变 + 按压鼓起都只改自己的 graphicsLayer（链结构不变，无残影）。
            Box(Modifier
                .offset {
                    IntOffset(
                        // BoxWithConstraints 本身无 padding，胶囊 offset 要自己带 padPx
                        (indicator.value * tabW + padPx).roundToInt(),
                        padPx.roundToInt()
                    )
                }
                .width(pillWDp).height(pillHDp)
                .liquidGlassSurface(
                    // ★采样 combined：页面 + 镜像图标 ⇒ 胶囊内部是真·折射后的图标文字
                    backdrop = pillBd,
                    // 胶囊圆角 = 高度的一半（56 / 2 = 28）⇒ 真胶囊，不是圆角矩形
                    corner = 28,
                    // ★「狠」不靠带宽，靠放大（2026-12-04 三档实测结论）：
                    //   · 带宽只决定「多大面积参与弯折」，22dp 已覆盖胶囊大半圈，
                    //     中间只剩 12dp 平面 —— 这旋钮到顶了，但对观感几乎没贡献。
                    //   · 位移决定「弯多狠」，可它带方向性：5dp 就把正圆环拉成竖椭圆，
                    //     像图标被拉坏。所以位移守在 3.5dp。
                    //   · 真正的狠劲来自镜像层 magnify 1.15：等比放大，圆还是圆，
                    //     但图标文字明显比外面大一圈、笔画更饱满 —— 一眼就能看出
                    //     「这东西在玻璃里面、被放大了」。带宽收到 14dp 只留边缘一圈弯折。
                    // ★色散必须关：11sp 的字被 3dp 色散镶一圈彩边，像压坏的印刷品。
                    // ★位移 ≤ 11dp：再大就把底栏下沿那条高光拽进胶囊（底部亮带 + 彩虹碎点）。
                    refract = 10f,
                    refractAmount = 3.5f,
                    chromatic = false,
                    depth = false,
                    // ★frost 必须是 0：胶囊采样的是镜像图标 + 文字，任何模糊都在糊字
                    //   （LiquidGlass 里 frost<=0 会整个跳过 blur）
                    frost = 0f,
                    // 白膜不能太厚：图标现在在胶囊**里面**，膜越厚字越淡
                    veilAlpha = if (dark) 0.10f else 0.10f,
                    tint = if (dark) Color(0xFF8FA6DC) else Color(0xFFE3EBFF),
                    tintAlpha = 0.05f,
                    // ★同底栏本体：去掉胶囊白边（用户要求），色散仍关（防 11sp 字糊）。
                    topHighlight = false,
                    showShadow = false,
                    edgeWidth = 0f,
                    innerRim = false,  // ★去白边：胶囊那圈自绘描边也去掉
                    // ★缩放放库的 layerBlock：连玻璃带采样内容一起缩放，
                    //   39% 放大时字才不会被裁一半（官方 2.0.2 同款做法）
                    layerBlock = {
                        val s = pillScale(shapeVel.value, pressProgress)
                        scaleX = s.first
                        scaleY = s.second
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
