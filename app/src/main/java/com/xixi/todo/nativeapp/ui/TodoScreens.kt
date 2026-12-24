package com.xixi.todo.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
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
    /** 左右滑动切页：传 Δ页（-1 上一页 / +1 下一页） */
    onSwipePage: (Int) -> Unit = {}
) {
    val today = java.time.LocalDate.now().toString()
    // ★滚动时每条卡片重组都要算一遍"明天"，提到父级算一次传下去。
    //   LocalDate.parse 在软件渲染的模拟器上尤其贵，列表一滚就是几十次重复解析。
    val tomorrow = remember(today) { plusDaysSafe(today, 1) }
    var swipeAccum by remember { mutableFloatStateOf(0f) }
    // ★用 rememberUpdatedState 拿最新回调；pointerInput key 必须是稳定 Unit。
    //   原来把 onSwipePage（内联 lambda，每次重组新实例）当 key，会导致手势中途被取消。
    // ★7 个回调打包成 @Stable 容器一次，避免每行 7 个内联 lambda 导致全量重组
    val cb = remember(onToggle, onPin, onEdit, onDelete, onDetail, onToggleSelect, onEnterMulti) {
        RowCallbacks(onToggle, onPin, onEdit, onDelete, onDetail, onToggleSelect, onEnterMulti)
    }
    val currentSwipePage by rememberUpdatedState(onSwipePage)
    Box(Modifier.fillMaxSize().pointerInput(Unit) {
        detectHorizontalDragGestures(
            onHorizontalDrag = { change, dragAmount ->
                change.consume()
                swipeAccum += dragAmount
            },
            onDragEnd = {
                val page = (swipeAccum / (size.width * 0.35f)).toInt()
                if (page != 0) currentSwipePage(page)
                swipeAccum = 0f
            },
            onDragCancel = { swipeAccum = 0f }
        )
    }) {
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

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
        ) {
            items(todos, key = { it.id }) { t ->
                TodoRow(t, today, tomorrow, cb, multiSelect, t.id in selectedIds)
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

/** 列表行里的轻量图标按钮：无 interactionSource、无 spring 动画，只保留点击。 */
@Composable
fun FlatIconButton(
    label: String, onClick: () -> Unit, tint: Color,
    modifier: Modifier = Modifier, content: @Composable () -> Unit
) {
    Box(modifier.size(34.dp).drawBehind {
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
    compact: Boolean = false
) {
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
    Row(
        // ★每条待办加高加厚实：纵向内边距 8→15dp、卡片间距 8→10dp；
        //   文字放大一档、标题与元信息之间留呼吸，不再挤成扁扁一条。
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
        // 多选模式：勾选框变成选择框（选中=靛紫实心勾）
        if (multiSelect) {
            Checkbox(checked = selected, onCheckedChange = { cb.toggleSelect(todo.id) },
                modifier = Modifier.size(22.dp))
        } else {
            Checkbox(checked = todo.done, onCheckedChange = { cb.toggle(todo) }, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(if (compact) 6.dp else 10.dp))
        // ★非多选：点看详情、长按进多选；多选模式：点整行切换选择
        Column(
            Modifier.weight(1f).safeCombinedClickable(
                onLongClickLabel = "进入多选",
                onLongClick = if (multiSelect) null else ({ cb.enterMulti(todo.id) }),
                onClick = if (multiSelect) ({ cb.toggleSelect(todo.id) }) else ({ cb.detail(todo) })
            )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 优先级彩色标签（高红/中橙/低绿，对齐桌面）；窄卡隐藏，给标题留空间
                if (!compact) {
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
                    fontSize = if (compact) 14.sp else 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    textDecoration = if (todo.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f)
                )
            }
            val meta = listOf(dueText, todo.time, repeatText, todo.note.takeIf { it.isNotBlank() })
                .filter { !it.isNullOrBlank() }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(meta, color = if (overdue) DangerRed else InkMuted, fontSize = 12.sp,
                    maxLines = if (compact) 1 else Int.MAX_VALUE,
                    overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip)
            }
        }
        // 三个操作统一方形玻璃按钮（带震动 + 按压回弹）；多选与窄卡隐藏，窄卡编辑/删除走详情弹窗
        if (!multiSelect && !compact) Row(verticalAlignment = Alignment.CenterVertically) {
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

fun isValidDate(s: String): Boolean = try {
    if (s.length != 10) false else {
        java.time.LocalDate.parse(s); true
    }
} catch (t: Throwable) { false }

fun plusDaysSafe(s: String, n: Int): String = try {
    java.time.LocalDate.parse(s).plusDays(n.toLong()).toString()
} catch (t: Throwable) { "" }
