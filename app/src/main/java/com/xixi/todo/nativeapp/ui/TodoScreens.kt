package com.xixi.todo.nativeapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.github.hoomanmmd.fadeoutparticle.compose.fadeOutParticle
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xixi.todo.nativeapp.data.Todo
import com.xixi.todo.nativeapp.ui.liquid.LocalContentBackdrop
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
fun MainContent(
    todos: List<Todo>,
    allTodos: List<Todo>,
    filter: String,
    onToggle: (Todo) -> Unit,
    onPin: (Todo) -> Unit,
    onEdit: (Todo) -> Unit,
    onDelete: (Todo) -> Unit,
    onDetail: (Todo) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    multiSelect: Boolean = false,
    selectedIds: Set<String> = emptySet(),
    onToggleSelect: (String) -> Unit = {},
    onEnterMulti: (String) -> Unit = {},
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    /** 长按拖拽排序：回传当前显示顺序的 id 列表，由 TodoApp 写入 order 并持久化 */
    onReorder: (List<String>) -> Unit = {},
    /** 粒子消散调度；null 时退化为普通动画 */
    vanish: VanishCoordinator? = null
) {
    val today = java.time.LocalDate.now().toString()
    // ★滚动时每条卡片重组都要算一遍"明天"，提到父级算一次传下去。
    //   LocalDate.parse 在软件渲染的模拟器上尤其贵，列表一滚就是几十次重复解析。
    val tomorrow = remember(today) { plusDaysSafe(today, 1) }
    // ★7 个回调打包成 @Stable 容器一次，避免每行 7 个内联 lambda 导致全量重组
    val cb = remember(onToggle, onPin, onEdit, onDelete, onDetail, onToggleSelect, onEnterMulti) {
        RowCallbacks(onToggle, onPin, onEdit, onDelete, onDetail, onToggleSelect, onEnterMulti)
    }
    // ★长按直接拉住排序：不弹任何额外 UI，不进多选
    var draggingId by remember { mutableStateOf<String?>(null) }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    // ★拖拽期间只改本地顺序，松手才一次性写 order 并持久化（避免每跨一格就写盘/云同步导致卡顿）
    var dragOrder by remember { mutableStateOf<List<String>?>(null) }
    val liveDragging by rememberUpdatedState(draggingId)
    val liveDraggingIndex by rememberUpdatedState(draggingIndex)
    val liveTodos by rememberUpdatedState(todos)
    val liveReorder by rememberUpdatedState(onReorder)
    val hapticView = LocalView.current
    val density = LocalDensity.current
    // ★去掉左右滑切页：外层横向手势会与行内左滑删除/右滑完成抢事件导致误触，
    //   切页统一走底栏点击与长按拖动。
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize()
            .statusBarsPadding()
            .padding(top = 74.dp, start = 14.dp, end = 14.dp)
    ) {
        // ★进度条按「全部待办里非置顶的」算，跟桌面版口径一致：
        //  置顶是长期挂着的，算进去永远走不满。也不是按当前筛选算（那样切筛选就跳变）。
        val counted = allTodos.filter { !it.pinned }
        val done = counted.count { it.done }
        // ★与桌面 Math.round 一致（原来整数除法 2/3 得 66%，桌面是 67%）
        val pct = if (counted.isEmpty()) 0 else kotlin.math.round((done * 100.0) / counted.size).toInt()
        // 进度区做成一张完整玻璃卡：标题 + 计数 + 百分比，进度条内嵌卡底，不再分离
        Column(
            Modifier.fillMaxWidth().glassStatic(corner = Radii.SUB, veil = 0.45f, flat = true)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("完成进度", color = InkSecondary, fontSize = Type.CAPTION)
                Spacer(Modifier.weight(1f))
                // 显示 "0/1" 计数 + 百分比，比单独一个 0% 信息量更足
                Text(
                    if (counted.isEmpty()) "全部置顶" else "$done/${counted.size}",
                    color = InkMuted, fontSize = Type.CAPTION
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "$pct%", color = AccentIndigo,
                    fontWeight = FontWeight.Bold, fontSize = Type.BODY
                )
            }
            Spacer(Modifier.height(10.dp))
            // 进度条内嵌：0% 时留一个极淡起始点，不是一条死灰线
            Box(
                Modifier.fillMaxWidth().height(5.dp)
                    .background(InkMuted.copy(0.12f), CircleShape)
            ) {
                if (pct > 0) {
                    Box(Modifier.fillMaxWidth(pct / 100f).height(5.dp)
                        .background(AccentIndigo, CircleShape))
                } else {
                    Box(Modifier.size(5.dp).background(AccentIndigo.copy(0.35f), CircleShape))
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        if (todos.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("这里空空如也", color = InkSecondary, fontSize = Type.BODY)
                    Spacer(Modifier.height(6.dp))
                    Text("点右下角 + 添加一条吧", color = InkMuted, fontSize = Type.CAPTION)
                }
            }
            return@Column
        }

        val orderedTodos = remember(todos, dragOrder) {
            val local = dragOrder
            if (local == null) todos else {
                val rank = local.withIndex().associate { it.value to it.index }
                todos.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).pointerInput(Unit) {
                // 自实现长按拖拽：280ms 按住即拉起，Initial pass 消费后续移动，
                // 不与行级左右滑、LazyColumn 竖向滚动抢事件
                val slopPx = with(density) { 12.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val pointerId = down.id
                    val startX = down.position.x
                    val startY = down.position.y
                    val pressStart = down.uptimeMillis
                    var dragging = false
                    var lastY = startY
                    while (true) {
                        val remaining = if (!dragging)
                            280L - (android.os.SystemClock.uptimeMillis() - pressStart)
                        else Long.MAX_VALUE
                        val ev = withTimeoutOrNull(remaining.coerceAtLeast(1L)) {
                            awaitPointerEvent(PointerEventPass.Initial)
                        }
                        if (ev == null) {
                            if (!dragging) {
                                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                    startY >= it.offset && startY <= it.offset + it.size
                                }
                                val key = hit?.key as? String
                                if (key != null) {
                                    dragging = true
                                    draggingId = key
                                    draggingIndex = hit.index
                                    dragOffsetY = 0f
                                    lastY = startY
                                    SafeTap.tap(hapticView)
                                } else break
                            }
                            continue
                        }
                        val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!ch.pressed) break
                        if (!dragging) {
                            if (kotlin.math.abs(ch.position.x - startX) > slopPx ||
                                kotlin.math.abs(ch.position.y - startY) > slopPx) break
                            continue
                        }
                        ch.consume()
                        dragOffsetY += ch.position.y - lastY
                        lastY = ch.position.y
                        val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                            ch.position.y >= it.offset && ch.position.y <= it.offset + it.size
                        }
                        val targetKey = target?.key as? String
                        val moving = liveDragging
                        if (target != null && targetKey != null && moving != null && targetKey != moving) {
                            val ids = (dragOrder ?: liveTodos.map { it.id }).toMutableList()
                            val from = ids.indexOf(moving)
                            val to = ids.indexOf(targetKey)
                            if (from >= 0 && to >= 0 && from != to) {
                                ids.removeAt(from)
                                ids.add(to, moving)
                                dragOrder = ids
                                draggingIndex = to
                                dragOffsetY = 0f
                                SafeTap.tap(hapticView)
                            }
                        }
                    }
                    if (dragging) {
                        val finalOrder = dragOrder
                        draggingId = null
                        draggingIndex = -1
                        dragOffsetY = 0f
                        dragOrder = null
                        if (finalOrder != null) liveReorder(finalOrder)
                    }
                }
            },
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
        ) {
            items(orderedTodos, key = { it.id }) { t ->
                val isDragging = t.id == draggingId
                // ★不能用 remember(allTodos, t.id)：allTodos 是 SnapshotStateList，引用不变，
                //   remember 永不失效，新增分项后一直显示旧 kids（1/2 不更新）
                val kids = allTodos.filter { it.parentId == t.id }.sortedWith(
                    compareBy<Todo> { it.done }
                        .thenBy { it.order ?: Int.MAX_VALUE }
                        .thenBy { it.createdAt }
                )
                val vanishState = vanish?.stateFor(t.id)
                val parentVanishing = vanish?.isVanishing(t.id) == true
                Column(
                    Modifier.fillMaxWidth()
                        .then(if (vanishState != null) Modifier.fadeOutParticle(vanishState, applyPadding = false)
                              else Modifier)
                        .animateItem()
                        .zIndex(if (isDragging) 2f else 0f)
                        .graphicsLayer {
                            if (isDragging) {
                                translationY = dragOffsetY
                                scaleX = 1.02f
                                scaleY = 1.02f
                            }
                        }
                ) {
                    TodoRow(t, today, tomorrow, cb, multiSelect, t.id in selectedIds,
                        dragEnabled = draggingId == null,
                        subtaskProgress = if (kids.isEmpty()) "" else "${kids.count { it.done }}/${kids.size}",
                        forceStrike = vanish?.isStriking(t.id) == true,
                        interactionEnabled = !parentVanishing,
                        restoring = vanish?.isRestoring(t.id) == true)
                    kids.forEach { k ->
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().padding(start = 26.dp)) {
                            TodoRow(k, today, tomorrow, cb, multiSelect, k.id in selectedIds,
                                dragEnabled = draggingId == null, subtask = true,
                                interactionEnabled = !parentVanishing,
                                forceStrike = vanish?.isStriking(k.id) == true,
                                restoring = vanish?.isRestoring(k.id) == true)
                        }
                    }
                }
            }
            // 尾巴留白：唯一一处让位底栏，别在 Column 上再留一遍。
            // ★快速语法引导已改成首次打开弹一次（见 TodoApp.showGuide），不再常驻这里。
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
    }
}

/**
 * ★列表行专用轻量玻璃（2026-12-04 性能优化）：
 *   不用 glassStatic（composed + graphicsLayer + Path clipPath），
 *   直接 drawBehind 画一层填充 + 一条边。视觉几乎一样，但零离屏层、零 composed。
 *   LazyColumn 滚动时每行都要重组，这里省下的成本乘以可见行数。
 */
/** 原 App 平面卡片材质（列表行与卡片视图分组卡共用） */
fun Modifier.flatCard(veil: Float, dark: Boolean): Modifier = this.drawBehind {
    val cr = androidx.compose.ui.geometry.CornerRadius(Radii.SUB.dp.toPx(), Radii.SUB.dp.toPx())
    drawRoundRect(
        color = if (dark) Color(0xFF1E293B).copy(alpha = veil.coerceAtMost(0.92f))
                else Color(0xFFFFFFFF).copy(alpha = veil.coerceAtMost(0.92f)),
        cornerRadius = cr
    )
    drawRoundRect(
        color = Color.Black.copy(alpha = if (dark) 0.12f else 0.05f),
        cornerRadius = cr, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
    )
}

/**
 * ★列表行回调容器：@Stable 让 Compose 能跳过参数未变化的行（原来 7 个内联 lambda 每次重组都新建）。
 * 卡片视图与原列表共用同一套行回调。
 */
@Stable
class RowCallbacks(
    val toggle: (Todo) -> Unit,
    val pin: (Todo) -> Unit,
    val edit: (Todo) -> Unit,
    val delete: (Todo) -> Unit,
    val detail: (Todo) -> Unit,
    val toggleSelect: (String) -> Unit,
    val enterMulti: (String) -> Unit
)

/**
 * ★左右滑动作容器（2026-12-29 第三次修订：彻底去掉抽搐）。
 *
 * 旧实现抽搐的两个根因：
 *   1. 松手时先 swiping=false 再协程 snapTo(finalX)：中间一帧读到的还是旧值 0 → 先跳回再弹出
 *   2. 拖动期间 dragOffset 是组合期读取的 State，每帧重组整行内容
 *
 * 现在只用一个偏移状态 x 驱动全部动画（拖动/回弹/滑出），且只在 graphicsLayer 与
 * drawBehind 的绘制阶段读它 —— 拖动零重组；松手直接从当前 x 起算动画，不经过 0；
 * 删除先滑出屏幕再真删，完成先触发勾选再回弹；越过阈值给一次轻震动。
 */
@Composable
fun SwipeActionBox(
    todo: Todo,
    enabled: Boolean,
    onDelete: () -> Unit,
    onToggle: () -> Unit,
    content: @Composable (swiping: Boolean, swipeConsumedClick: Boolean) -> Unit
) {
    var x by remember(todo.id) { mutableFloatStateOf(0f) }
    var rowWidth by remember(todo.id) { mutableFloatStateOf(0f) }
    var swiping by remember(todo.id) { mutableStateOf(false) }
    var swipeConsumedClick by remember(todo.id) { mutableStateOf(false) }
    val swipeScope = rememberCoroutineScope()
    val animJob = remember(todo.id) { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val clickResetJob = remember(todo.id) { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val density = LocalDensity.current
    val hapticView = LocalView.current
    val threshold = with(density) { 84.dp.toPx() }
    val flingDistance = with(density) { 40.dp.toPx() }
    val flingVelocity = with(density) { 420.dp.toPx() }
    val slop = with(density) { 12.dp.toPx() }
    val maxPull = threshold * 1.5f
    val maxDamp = threshold * 1.1f

    Box(Modifier.fillMaxWidth().onSizeChanged { rowWidth = it.width.toFloat() }) {
        // 背景提示：drawBehind 在绘制阶段读 x，不触发重组
        Box(
            Modifier.matchParentSize()
                .clip(RoundedCornerShape(Radii.SUB))
                .drawBehind {
                    val v = x
                    if (v == 0f || !enabled) return@drawBehind
                    val p = (kotlin.math.abs(v) / threshold).coerceIn(0f, 1f)
                    drawRoundRect(
                        color = if (v < 0f) Color(0xFFFF5A5F).copy(alpha = 0.12f + 0.28f * p)
                                else Color(0xFF35C08A).copy(alpha = 0.12f + 0.28f * p),
                        cornerRadius = CornerRadius(Radii.SUB.dp.toPx(), Radii.SUB.dp.toPx())
                    )
                }
        ) {
            TodoIcon(
                TodoIcon.DELETE, null, tint = Color.White,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).size(22.dp)
                    .graphicsLayer {
                        val v = x
                        alpha = if (v < 0f) (kotlin.math.abs(v) / (threshold * 0.55f)).coerceIn(0f, 1f) else 0f
                    }
            )
            TodoIcon(
                TodoIcon.DONE, null, tint = Color.White,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 18.dp).size(22.dp)
                    .graphicsLayer {
                        val v = x
                        alpha = if (v > 0f) (v / (threshold * 0.55f)).coerceIn(0f, 1f) else 0f
                    }
            )
        }
        Box(
            // ★抽搐根因：graphicsLayer 必须放在 pointerInput 之后（内层）。
            //   之前 graphicsLayer 在外层，节点平移会参与指针坐标的逆变换：
            //   手指一动 dx → 行平移 dx → 本地坐标又少 dx → 收到 dx-x，形成负反馈抖动。
            Modifier.fillMaxWidth()
                .pointerInput(todo.id, enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // 取消上一次未完成的回弹/滑出动画，并从当前偏移继续，避免按下一瞬间跳位
                        animJob[0]?.cancel()
                        val baseX = x
                        var axis: String? = null
                        var lastTime = down.uptimeMillis
                        var lastX = down.position.x
                        var velocityX = 0f
                        var finalX = baseX
                        var finalDx = 0f
                        var crossed = kotlin.math.abs(baseX) >= threshold
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = ch.position.x - down.position.x
                            val dy = ch.position.y - down.position.y
                            val dt = ch.uptimeMillis - lastTime
                            if (dt > 0) {
                                velocityX = (ch.position.x - lastX) / dt * 1000f
                                lastTime = ch.uptimeMillis
                                lastX = ch.position.x
                            }
                            // 先锁方向再判抬手：极快甩动时 move 与 up 合并，也能认出这是横滑
                            if (axis == null && (kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop)) {
                                axis = if (kotlin.math.abs(dx) > slop &&
                                    kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.6f) "h" else "v"
                                if (axis == "h") {
                                    swipeConsumedClick = true
                                    swiping = true
                                }
                            }
                            if (!ch.pressed) {
                                finalDx = dx
                                finalX = (baseX + dx).coerceIn(-maxPull, maxPull)
                                if (axis == "h") ch.consume()
                                break
                            }
                            if (axis == "h") {
                                ch.consume()
                                // 以按下时的偏移为基准叠加；拉过 1.1 倍阈值后阻尼
                                val raw = baseX + dx
                                val over = kotlin.math.abs(raw) - maxDamp
                                val damped = if (over > 0f) {
                                    val sign = if (raw < 0f) -1f else 1f
                                    sign * (maxDamp + over * 0.35f)
                                } else raw
                                val clamped = damped.coerceIn(-maxPull, maxPull)
                                x = clamped
                                finalDx = dx
                                finalX = clamped
                                if (!crossed && kotlin.math.abs(clamped) >= threshold) {
                                    crossed = true
                                    SafeTap.tap(hapticView)
                                }
                            } else if (axis == "v") {
                                break
                            }
                        }
                        if (axis == "h") {
                            // 连续快滑时先取消上一次的点击抑制重置，避免半路放行误开详情
                            clickResetJob[0]?.cancel()
                            swipeConsumedClick = true
                            val isFling = kotlin.math.abs(finalDx) >= flingDistance &&
                                kotlin.math.abs(velocityX) >= flingVelocity
                            val fireDelete = finalX <= -threshold || (isFling && finalX < 0f)
                            val fireToggle = finalX >= threshold || (isFling && finalX > 0f)
                            swiping = false
                            animJob[0] = swipeScope.launch {
                                if (fireDelete) {
                                    // 滑出整行宽度后再删，避免半路消失的跳变
                                    val out = -(rowWidth.takeIf { it > 0f } ?: (threshold * 3f)) - 24.dp.toPx()
                                    animate(x, out, animationSpec = tween(170)) { v, _ -> x = v }
                                    onDelete()
                                } else {
                                    // 先平滑回弹到原位，再执行完成/恢复，避免行突然消失或变色
                                    animate(x, 0f, animationSpec = tween(150)) { v, _ -> x = v }
                                    if (fireToggle) onToggle()
                                }
                            }
                            clickResetJob[0] = swipeScope.launch {
                                delay(180)
                                swipeConsumedClick = false
                            }
                        } else {
                            swiping = false
                            if (x != 0f) {
                                animJob[0] = swipeScope.launch {
                                    animate(x, 0f, animationSpec = tween(160)) { v, _ -> x = v }
                                }
                            }
                        }
                    }
                }
                .graphicsLayer { translationX = x }
        ) { content(swiping, swipeConsumedClick) }
    }
}

/** 列表行里的轻量图标按钮：无 interactionSource、无 spring 动画，只保留点击。 */
@Composable
fun FlatIconButton(
    label: String, onClick: () -> Unit, tint: Color,
    modifier: Modifier = Modifier, content: @Composable () -> Unit
) {
    Box(modifier.size(34.dp).drawBehind {
        // 2026-12-30 内联小钮统一正圆，不再用 8dp 圆角方框
        val cr = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx())
        drawRoundRect(color = Color.White.copy(alpha = 0.10f), cornerRadius = cr)
        drawRoundRect(color = Color.Black.copy(alpha = 0.05f), cornerRadius = cr,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()))
    }.safeClickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        content()
    }
}

@Composable
fun TodoRow(
    todo: Todo,
    today: String,
    tomorrow: String,
    cb: RowCallbacks,
    multiSelect: Boolean = false,
    selected: Boolean = false,
    /** false=透出外层分组卡玻璃面（卡片视图用），行内容与原列表完全一致 */
    flat: Boolean = true,
    /** true=两列窄卡专用：隐藏右侧三钮，避免标题被挤没（编辑/删除走详情弹窗） */
    compact: Boolean = false,
    /** 长按拖拽排序期间禁用左右滑，避免两种手势抢同一串指针事件 */
    dragEnabled: Boolean = true,
    /** true=分项（缩进由外层负责，隐藏右侧三钮、字号小一档） */
    subtask: Boolean = false,
    /** 大项的分项进度文本，如 "1/3"；空串不显示 */
    subtaskProgress: String = "",
    /** 消散中的粒子状态；非 null 时才启用离屏粒子层，平时零开销 */
    vanishState: com.github.hoomanmmd.fadeoutparticle.compose.FadeOutParticleState? = null,
    /** 完成提交前先划掉标题 */
    forceStrike: Boolean = false,
    /** 消散期间禁用点击与滑动 */
    interactionEnabled: Boolean = true,
    /** 恢复时淡入，不生硬出现 */
    restoring: Boolean = false
) {
    val fadeAnim = remember { Animatable(if (restoring) 0f else 1f) }
    LaunchedEffect(restoring) {
        if (restoring) {
            fadeAnim.snapTo(0f)
            fadeAnim.animateTo(1f, tween(260))
        }
    }
    // 日期可能是脏数据，parse 前先校验，否则 "2026-1-5" 也能比；格式不对就当不逾期
    val overdue = !todo.done && isValidDate(todo.due) && todo.due < today
    // 重复值存英文（跟桌面同一份数据），显示时翻成中文
    val repeatText = when (todo.repeat) {
        "daily" -> "每天"; "weekday" -> "工作日"; "weekly" -> "每周"
        "monthly" -> "每月"; "yearly" -> "每年"; else -> ""
    }
    // 优先级配色对齐桌面 --prio-high/medium/low
    val prioColor = when (todo.priority) {
        "high" -> Color(0xFFFF5A5F)
        "low" -> Color(0xFF35C08A)
        else -> Color(0xFFF5A524)
    }
    val prioText = when (todo.priority) {
        "high" -> "高"; "low" -> "低"; else -> "中"
    }
    val dueText = when {
        todo.due.isBlank() -> ""
        todo.due == today -> "今天"
        todo.due == tomorrow -> "明天"
        overdue -> "逾期"
        todo.due.length >= 5 -> todo.due.substring(5)
        else -> todo.due
    }
    // 左滑删除 / 右滑完成：统一走 SwipeActionBox 的方向锁定 + 位移/速度判定
    Box(Modifier.fillMaxWidth().graphicsLayer { alpha = fadeAnim.value }.then(
        if (vanishState != null) Modifier.fadeOutParticle(vanishState, applyPadding = false)
        else Modifier
    )) {
    SwipeActionBox(
        todo = todo,
        enabled = !multiSelect && dragEnabled && interactionEnabled,
        onDelete = { cb.delete(todo) },
        onToggle = { cb.toggle(todo) }
    ) { swiping, swipeConsumedClick ->
        // ★滑动抑制标志必须在点击回调执行时读最新值：组合期读旧闭包会让同帧抬起误开详情
        val liveSwiping = androidx.compose.runtime.rememberUpdatedState(swiping)
        val liveSwipeConsumedClick = androidx.compose.runtime.rememberUpdatedState(swipeConsumedClick)
        Row(
            Modifier.fillMaxWidth()
                .then(if (flat || (multiSelect && selected)) Modifier.flatCard(
                    veil = if (multiSelect && selected) 0.75f else 0.55f,
                    dark = com.xixi.todo.nativeapp.ui.theme.LocalIsDark.current)
                else Modifier)
                .then(if (multiSelect && selected) Modifier.border(
                    1.dp, AccentIndigo, RoundedCornerShape(Radii.SUB)) else Modifier)
                .padding(horizontal = if (compact) 8.dp else 12.dp,
                    vertical = if (flat) 15.dp else if (compact) 8.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        // 多选模式：圆形选择框；普通模式：圆形勾选钮（全站统一圆角）
        if (multiSelect) {
            RoundSelectBox(selected) { cb.toggleSelect(todo.id) }
        } else {
            RoundCheckBox(todo.done) { cb.toggle(todo) }
        }
        Spacer(Modifier.width(if (compact) 6.dp else 10.dp))
        // ★长按不再弹多选/额外 UI，直接由列表长按拖拽排序；点标题看详情
        Column(
            Modifier.weight(1f).safeClickable(
                enabled = interactionEnabled,
                onClickLabel = "查看详情",
                onClick = if (multiSelect) ({ cb.toggleSelect(todo.id) })
                          else ({ if (!liveSwipeConsumedClick.value && !liveSwiping.value) cb.detail(todo) })
            )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 优先级彩色标签（高红/中橙/低绿，对齐桌面）；窄卡与分项隐藏（分项优先级跟随大项）
                if (!compact && !subtask) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(prioColor.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(prioText, color = prioColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    todo.title,
                    color = if (todo.done) InkMuted else Ink,
                    fontSize = if (compact || subtask) 14.sp else 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    modifier =             Modifier.weight(1f).strikeThrough(todo.done || forceStrike)
                )
            }
            val meta = listOf(dueText, todo.time, repeatText, todo.note.takeIf { it.isNotBlank() })
                .filter { !it.isNullOrBlank() }.joinToString(" · ")
            val metaLine = when {
                subtaskProgress.isNotBlank() && meta.isNotBlank() -> "$meta  ·  ↳ $subtaskProgress"
                subtaskProgress.isNotBlank() -> "↳ $subtaskProgress"
                else -> meta
            }
            // ★分项只显示任务标题：时间/重复/备注继承自大项，不在分项行重复显示
            if (metaLine.isNotBlank() && !subtask) {
                Spacer(Modifier.height(5.dp))
                Text(metaLine,
                    color = if (overdue) DangerRed else if (subtaskProgress.isNotBlank() && meta.isBlank()) AccentIndigo else InkMuted,
                    fontSize = 12.sp,
                    maxLines = if (compact) 1 else Int.MAX_VALUE,
                    overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip)
            }
        }
        // 三个操作统一方形玻璃按钮（带震动 + 按压回弹）；多选与窄卡隐藏，窄卡编辑/删除走详情弹窗
        if (!multiSelect && !compact && !subtask) Row(verticalAlignment = Alignment.CenterVertically) {
            FlatIconButton("置顶", { cb.pin(todo) }, tint = if (todo.pinned) AccentIndigo else InkMuted) {
                TodoIcon(TodoIcon.PIN, null, tint = if (todo.pinned) AccentIndigo else InkMuted,
                    modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(4.dp))
            FlatIconButton("编辑", { cb.edit(todo) }, tint = InkSecondary) {
                TodoIcon(TodoIcon.EDIT, null, tint = InkSecondary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(4.dp))
            FlatIconButton("删除", { cb.delete(todo) }, tint = com.xixi.todo.nativeapp.ui.theme.Palette.dangerSoft) {
                TodoIcon(TodoIcon.DELETE, null,
                    tint = com.xixi.todo.nativeapp.ui.theme.Palette.dangerSoft,
                    modifier = Modifier.size(20.dp))
            }
        }
        }
    }
    }
}

/** 方形勾选框（2026-12-30 回退：按用户要求恢复方框风格，4dp 小圆角） */
@Composable
fun RoundCheckBox(done: Boolean, tint: Color? = null, onClick: () -> Unit) {
    val inkMuted = InkMuted
    val accent = tint ?: AccentIndigo
    Canvas(
        Modifier.size(22.dp).clip(RoundedCornerShape(5.dp))
            .safeClickable(onClickLabel = if (done) "取消完成" else "完成", onClick = onClick)
    ) {
        val st = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        val r = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx(), 5.dp.toPx())
        if (done) {
            drawRoundRect(accent, size = size, cornerRadius = r)
            drawLine(Color.White, Offset(size.width * 0.24f, size.height * 0.52f),
                Offset(size.width * 0.42f, size.height * 0.70f), size.width * 0.12f, StrokeCap.Round)
            drawLine(Color.White, Offset(size.width * 0.42f, size.height * 0.70f),
                Offset(size.width * 0.78f, size.height * 0.30f), size.width * 0.12f, StrokeCap.Round)
        } else {
            val d = 2.dp.toPx()
            drawRoundRect(inkMuted, topLeft = Offset(d / 2, d / 2),
                size = androidx.compose.ui.geometry.Size(size.width - d, size.height - d),
                cornerRadius = r, style = st)
        }
    }
}

/** 多选方形选择框（选中=靛蓝实心勾） */
@Composable
fun RoundSelectBox(selected: Boolean, onClick: () -> Unit) {
    val accent = AccentIndigo
    Canvas(
        Modifier.size(22.dp).clip(RoundedCornerShape(5.dp))
            .safeClickable(onClickLabel = if (selected) "取消选择" else "选择", onClick = onClick)
    ) {
        val st = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        val r = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx(), 5.dp.toPx())
        if (selected) {
            drawRoundRect(accent, size = size, cornerRadius = r)
            drawLine(Color.White, Offset(size.width * 0.24f, size.height * 0.52f),
                Offset(size.width * 0.42f, size.height * 0.70f), size.width * 0.12f, StrokeCap.Round)
            drawLine(Color.White, Offset(size.width * 0.42f, size.height * 0.70f),
                Offset(size.width * 0.78f, size.height * 0.30f), size.width * 0.12f, StrokeCap.Round)
        } else {
            val d = 2.dp.toPx()
            drawRoundRect(accent.copy(alpha = 0.55f), topLeft = Offset(d / 2, d / 2),
                size = androidx.compose.ui.geometry.Size(size.width - d, size.height - d),
                cornerRadius = r, style = st)
        }
    }
}

/** 卡片视图 LazyColumn 长按拖拽排序（必须挂在 LazyColumn 自身上，坐标系才与 visibleItemsInfo 对齐） */
@Composable
fun Modifier.longPressTodoReorder(
    listState: androidx.compose.foundation.lazy.LazyListState,
    draggingId: androidx.compose.runtime.MutableState<String?>,
    validIds: List<String>,
    onMove: (String, String) -> Unit,
    onCommit: () -> Unit
): Modifier {
    val density = LocalDensity.current
    val haptic = LocalView.current
    val liveValid by rememberUpdatedState(validIds)
    val liveMove by rememberUpdatedState(onMove)
    val liveCommit by rememberUpdatedState(onCommit)
    return this.pointerInput(Unit) {
        val slopPx = with(density) { 12.dp.toPx() }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val pointerId = down.id
            val startX = down.position.x
            val startY = down.position.y
            val pressStart = down.uptimeMillis
            var dragging = false
            while (true) {
                val remaining = if (!dragging)
                    300L - (android.os.SystemClock.uptimeMillis() - pressStart)
                else Long.MAX_VALUE
                val ev = withTimeoutOrNull(remaining.coerceAtLeast(1L)) {
                    awaitPointerEvent(PointerEventPass.Initial)
                }
                if (ev == null) {
                    if (!dragging) {
                        val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                            startY >= it.offset && startY <= it.offset + it.size
                        }
                        val key = hit?.key as? String
                        if (key != null && liveValid.contains(key)) {
                            dragging = true
                            draggingId.value = key
                            SafeTap.tap(haptic)
                        } else break
                    }
                    continue
                }
                val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                if (!ch.pressed) break
                if (!dragging) {
                    if (kotlin.math.abs(ch.position.x - startX) > slopPx ||
                        kotlin.math.abs(ch.position.y - startY) > slopPx) break
                    continue
                }
                ch.consume()
                val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                    ch.position.y >= it.offset && ch.position.y <= it.offset + it.size
                }
                val targetKey = target?.key as? String
                val moving = draggingId.value
                if (targetKey != null && moving != null && targetKey != moving &&
                    liveValid.contains(targetKey)) {
                    liveMove(moving, targetKey)
                    SafeTap.tap(haptic)
                }
            }
            if (dragging) {
                draggingId.value = null
                liveCommit()
            }
        }
    }
}

fun isValidDate(s: String): Boolean = try {
    if (s.length != 10) false else {
        java.time.LocalDate.parse(s); true
    }
} catch (t: Throwable) { false }

fun plusDaysSafe(s: String, n: Int): String = try {
    java.time.LocalDate.parse(s).plusDays(n.toLong()).toString()
} catch (t: Throwable) { "" }
