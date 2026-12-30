package com.xixi.todo.nativeapp.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xixi.todo.nativeapp.data.Categories
import com.xixi.todo.nativeapp.data.CategoryDef
import com.xixi.todo.nativeapp.data.Festivals
import com.xixi.todo.nativeapp.data.Todo
import com.xixi.todo.nativeapp.ui.liquid.glassStatic
import com.xixi.todo.nativeapp.ui.theme.AccentIndigo
import com.xixi.todo.nativeapp.ui.theme.DangerRed
import com.xixi.todo.nativeapp.ui.theme.Ink
import com.xixi.todo.nativeapp.ui.theme.InkMuted
import com.xixi.todo.nativeapp.ui.theme.InkSecondary
import com.xixi.todo.nativeapp.ui.theme.LocalIsDark
import com.xixi.todo.nativeapp.ui.theme.Palette
import com.xixi.todo.nativeapp.ui.theme.Radii
import com.xixi.todo.nativeapp.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

/* ============================================================
   卡片视图（2026-12-24 定版）

   设计判断（针对手机窄屏，在原 App 设计语言内做减法）：
     · 顶栏/底栏/背景/平面玻璃材质 100% 沿用原 App，不另起风格
     · 分类只做「识别色」而非大面积色块：淡色膜 + 彩色图标 + 黑白文字
     · 星标页保留两列分类卡，但行内只留必要信息，避免窄卡拥挤
     · 周视图改「一张周卡 7 行」一屏看全周，不再 7 张零散空卡
     · 月视图日历格用分类色小圆点，下方选中日列完整任务
     · 年视图 12 月紧凑卡，点月份直达该月日历，不再长滚动空卡
   ============================================================ */

private val LocalCardReorderModifier = staticCompositionLocalOf<Modifier> { Modifier }

/** 全量待办（含分项）：让分项行直接订阅 todos 状态，父页 remember 缓存大项列表时也能实时刷新勾选 */
private val LocalAllTodos = staticCompositionLocalOf<List<Todo>> { emptyList() }
private val LocalVanish = staticCompositionLocalOf<VanishCoordinator?> { null }

private data class CategoryStyle(val name: String, val color: Color, val symbol: String)

private val DEFAULT_STYLES = listOf(
    CategoryStyle("收集箱", Palette.blue, "box"),
    CategoryStyle("自媒体", Palette.orange, "horn"),
    CategoryStyle("工作", Palette.purple, "grid"),
    CategoryStyle("看书", Palette.teal, "book"),
    CategoryStyle("电影", Palette.successLight, "film"),
    CategoryStyle("购物", Palette.warnDeep, "cart"),
    CategoryStyle("生活", Palette.info, "home"),
    CategoryStyle("学习", Palette.violet, "pen")
)
private val SYMBOL_BY_NAME = DEFAULT_STYLES.associate { it.name to it.symbol }

/** 可编辑分类：每次组合从 TodoApp 传入当前定义，卡片视图与弹窗共用同一份。 */
private var ACTIVE_STYLES: List<CategoryStyle> = DEFAULT_STYLES
private val ACTIVE_BY_NAME get() = ACTIVE_STYLES.associateBy { it.name }

private fun stylesOf(defs: List<CategoryDef>): List<CategoryStyle> =
    if (defs.isEmpty()) DEFAULT_STYLES else defs.map {
        CategoryStyle(it.name, Categories.parseColor(it.colorHex), SYMBOL_BY_NAME[it.name] ?: "box")
    }

private fun Todo.cardCategory(): String =
    ACTIVE_BY_NAME[category]?.name ?: ACTIVE_STYLES.first().name

private fun Todo.cardStyle(): CategoryStyle =
    ACTIVE_BY_NAME[cardCategory()] ?: ACTIVE_STYLES.first()

private val DAY_COLORS = listOf(
    Palette.violet, Palette.teal, Palette.orange, Palette.teal,
    Palette.dangerSoft, Palette.orange, Palette.orange
)
private val MONTH_COLORS = listOf(
    Palette.violet, Palette.info, Palette.purple, Palette.successLight,
    Palette.successLight, Palette.teal, Palette.orange, Palette.warnDeep,
    Palette.orange, Palette.dangerSoft, Palette.blue, Palette.teal
)

/** 分类手绘线性图标 —— 与原 TodoIcon 同规格：24 网格、1.8 描边、圆头 */
@Composable
private fun CategoryIcon(symbol: String, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.width
        val st = Stroke(width = s * 0.075f, cap = StrokeCap.Round)
        when (symbol) {
            "box" -> {
                drawRect(tint, Offset(s * 0.14f, s * 0.28f), Size(s * 0.72f, s * 0.52f), style = st)
                drawLine(tint, Offset(s * 0.14f, s * 0.46f), Offset(s * 0.86f, s * 0.46f), s * 0.075f, StrokeCap.Round)
                drawLine(tint, Offset(s * 0.5f, s * 0.28f), Offset(s * 0.5f, s * 0.8f), s * 0.075f, StrokeCap.Round)
            }
            "horn" -> {
                val p = Path().apply {
                    moveTo(s * 0.16f, s * 0.4f); lineTo(s * 0.42f, s * 0.4f)
                    lineTo(s * 0.78f, s * 0.2f); lineTo(s * 0.78f, s * 0.8f)
                    lineTo(s * 0.42f, s * 0.6f); lineTo(s * 0.16f, s * 0.6f); close()
                }
                drawPath(p, tint, style = st)
            }
            "grid" -> {
                for (r in 0..1) for (c in 0..1) {
                    drawRect(tint, Offset(s * (0.18f + c * 0.34f), s * (0.18f + r * 0.34f)),
                        Size(s * 0.28f, s * 0.28f), style = st)
                }
            }
            "book" -> {
                drawLine(tint, Offset(s * 0.5f, s * 0.22f), Offset(s * 0.5f, s * 0.82f), s * 0.075f, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(s * 0.5f, s * 0.24f); lineTo(s * 0.16f, s * 0.24f)
                    lineTo(s * 0.16f, s * 0.78f); lineTo(s * 0.5f, s * 0.78f)
                }
                drawPath(p, tint, style = st)
                val p2 = Path().apply {
                    moveTo(s * 0.5f, s * 0.24f); lineTo(s * 0.84f, s * 0.24f)
                    lineTo(s * 0.84f, s * 0.78f); lineTo(s * 0.5f, s * 0.78f)
                }
                drawPath(p2, tint, style = st)
            }
            "film" -> {
                drawRect(tint, Offset(s * 0.14f, s * 0.22f), Size(s * 0.72f, s * 0.56f), style = st)
                drawLine(tint, Offset(s * 0.34f, s * 0.22f), Offset(s * 0.34f, s * 0.78f), s * 0.075f, StrokeCap.Round)
                drawLine(tint, Offset(s * 0.66f, s * 0.22f), Offset(s * 0.66f, s * 0.78f), s * 0.075f, StrokeCap.Round)
            }
            "cart" -> {
                drawLine(tint, Offset(s * 0.14f, s * 0.24f), Offset(s * 0.3f, s * 0.24f), s * 0.075f, StrokeCap.Round)
                drawLine(tint, Offset(s * 0.3f, s * 0.24f), Offset(s * 0.44f, s * 0.68f), s * 0.075f, StrokeCap.Round)
                drawLine(tint, Offset(s * 0.44f, s * 0.68f), Offset(s * 0.84f, s * 0.68f), s * 0.075f, StrokeCap.Round)
                drawLine(tint, Offset(s * 0.4f, s * 0.44f), Offset(s * 0.86f, s * 0.44f), s * 0.075f, StrokeCap.Round)
            }
            "home" -> {
                val p = Path().apply {
                    moveTo(s * 0.16f, s * 0.48f); lineTo(s * 0.5f, s * 0.18f)
                    lineTo(s * 0.84f, s * 0.48f)
                }
                drawPath(p, tint, style = st)
                drawRect(tint, Offset(s * 0.26f, s * 0.48f), Size(s * 0.48f, s * 0.34f), style = st)
            }
            "star" -> {
                val p = Path()
                for (i in 0..9) {
                    val a = Math.toRadians((-90 + i * 36).toDouble())
                    val rad = if (i % 2 == 0) s * 0.44f else s * 0.2f
                    val x = s / 2 + (Math.cos(a) * rad).toFloat()
                    val y = s / 2 + (Math.sin(a) * rad).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                drawPath(p, tint, style = st)
            }
            else -> {
                drawLine(tint, Offset(s * 0.24f, s * 0.76f), Offset(s * 0.76f, s * 0.24f), s * 0.075f, StrokeCap.Round)
                drawCircle(tint, s * 0.07f, Offset(s * 0.72f, s * 0.28f))
            }
        }
    }
}

/** 方形勾选框（与列表 RoundCheckBox 一致）：分类色描边 / 已完成灰实心白勾 */
@Composable
private fun CardCheckBox(done: Boolean, tint: Color, onClick: () -> Unit) {
    val muted = InkMuted
    Canvas(
        Modifier.size(20.dp).clip(RoundedCornerShape(5.dp))
            .safeClickable(onClickLabel = if (done) "取消完成" else "完成", onClick = onClick)
    ) {
        val st = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        val r = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx(), 5.dp.toPx())
        if (done) {
            drawRoundRect(muted, size = size, cornerRadius = r)
            drawLine(Color.White, Offset(size.width * 0.28f, size.height * 0.52f),
                Offset(size.width * 0.44f, size.height * 0.68f), size.width * 0.1f, StrokeCap.Round)
            drawLine(Color.White, Offset(size.width * 0.44f, size.height * 0.68f),
                Offset(size.width * 0.74f, size.height * 0.34f), size.width * 0.1f, StrokeCap.Round)
        } else {
            val d = 2.dp.toPx()
            drawRoundRect(tint, topLeft = Offset(d / 2, d / 2),
                size = androidx.compose.ui.geometry.Size(size.width - d, size.height - d),
                cornerRadius = r, style = st)
        }
    }
}

/** 星标：置顶靛蓝实心 / 未置顶灰空心（收一重彩色） */
@Composable
private fun StarMark(pinned: Boolean, onClick: () -> Unit) {
    val accent = AccentIndigo
    val muted = InkMuted
    Canvas(
        Modifier.size(22.dp).clip(CircleShape)
            .safeClickable(onClickLabel = "星标", onClick = onClick)
            .padding(3.dp)
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.width * 0.44f
        val p = Path()
        for (i in 0..9) {
            val angle = Math.toRadians((-90 + i * 36).toDouble())
            val rad = if (i % 2 == 0) r else r * 0.45f
            val x = cx + (Math.cos(angle) * rad).toFloat()
            val y = cy + (Math.sin(angle) * rad).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        if (pinned) drawPath(p, accent)
        else drawPath(p, muted, style = Stroke(width = size.width * 0.1f, cap = StrokeCap.Round))
    }
}

private enum class DateTag { NONE, SHORT, SHORT_RED, FULL }

/**
 * 卡片任务行：圆圈 + 标题 + 星标 + 精简元信息
 * ★窄卡只显示分类（和逾期提示），避免信息过密；宽卡显示完整日期与分类胶囊
 */
@Composable
private fun CardTaskLine(
    todo: Todo,
    today: String,
    dateTag: DateTag,
    showCategoryPill: Boolean,
    compact: Boolean,
    multiSelect: Boolean,
    selected: Boolean,
    cb: RowCallbacks,
    /** 紧凑卡（星标瀑布流 / 周月年概览）内也展开分项并支持直接勾选 */
    showKids: Boolean = false,
    selectedIds: Set<String> = emptySet(),
    /** 外层 LazyTaskRow 已包粒子层时传 false，避免双层离屏 */
    applyVanish: Boolean = true
) {
    val overdue = !todo.done && isValidDate(todo.due) && todo.due < today
    val cs = todo.cardStyle()
    val subKids = LocalAllTodos.current.filter { it.parentId == todo.id }
    val subProgress = if (subKids.isEmpty()) "" else "↳ ${subKids.count { it.done }}/${subKids.size}"
    val vanish = LocalVanish.current
    val vanishState = vanish?.stateFor(todo.id)
    val vEnabled = vanish?.isVanishing(todo.id) != true
    val vStrike = vanish?.isStriking(todo.id) == true
    val restoring = vanish?.isRestoring(todo.id) == true
    val fadeAnim = remember { Animatable(if (restoring) 0f else 1f) }
    LaunchedEffect(restoring) {
        if (restoring) {
            fadeAnim.snapTo(0f)
            fadeAnim.animateTo(1f, androidx.compose.animation.core.tween(260))
        }
    }
    Box(Modifier.fillMaxWidth().graphicsLayer { alpha = fadeAnim.value }.then(
        if (applyVanish && vanishState != null)
            Modifier.fadeOutTinted(vanishState, vanish?.tintFor(todo.id) ?: Color(0xFFFF5A5F))
        else Modifier
    )) {
    // 左滑删除 / 右滑完成 / 长按多选：与普通视图共用 SwipeActionBox 判定
    SwipeActionBox(
        todo = todo,
        enabled = !multiSelect && vEnabled,
        onDelete = { cb.delete(todo) },
        onToggle = { cb.toggle(todo) }
    ) { swiping, swipeConsumedClick ->
        val liveSwiping = androidx.compose.runtime.rememberUpdatedState(swiping)
        val liveSwipeConsumedClick = androidx.compose.runtime.rememberUpdatedState(swipeConsumedClick)
        Column {
        Row(
            Modifier.fillMaxWidth()
                .then(if (multiSelect && selected) Modifier.flatCard(veil = 0.75f, dark = LocalIsDark.current)
                else Modifier)
                .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = if (compact) 7.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        if (multiSelect) {
            RoundSelectBox(selected) { cb.toggleSelect(todo.id) }
        } else {
            CardCheckBox(todo.done, cs.color) { cb.toggle(todo) }
        }
        Spacer(Modifier.width(if (compact) 7.dp else 10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                todo.title,
                color = if (todo.done) InkMuted else Ink,
                fontSize = if (compact) 14.sp else 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                // ★长按不再进多选（让位给卡片视图长按拖拽排序）；点标题看详情
                modifier = Modifier.strikeThrough(todo.done || vStrike).safeClickable(
                    enabled = vEnabled,
                    onClickLabel = "查看详情",
                    onClick = if (multiSelect) ({ cb.toggleSelect(todo.id) })
                              else ({ if (!liveSwipeConsumedClick.value && !liveSwiping.value) cb.detail(todo) })
                )
            )
            val hasDate = dateTag != DateTag.NONE && isValidDate(todo.due)
            val showMeta = hasDate || (!compact && cs.name.isNotBlank()) || (compact && overdue) ||
                subProgress.isNotBlank()
            if (showMeta) {
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasDate) {
                        val label = when (dateTag) {
                            DateTag.SHORT, DateTag.SHORT_RED ->
                                if (todo.due == today) "今天"
                                else todo.due.substring(8).trimStart('0') + "日"
                            DateTag.FULL -> when (todo.due) {
                                today -> "今天"
                                plusDaysSafe(today, 1) -> "明天"
                                else -> todo.due.substring(5).replace("-", "月") + "日"
                            }
                            DateTag.NONE -> ""
                        }
                        // 年视图短日期胶囊按参考图统一红色；分类卡短日期蓝色、逾期才红
                        val red = dateTag == DateTag.SHORT_RED || overdue
                        val bg = if (red) DangerRed.copy(alpha = 0.12f) else Palette.info.copy(alpha = 0.12f)
                        val fg = if (red) DangerRed else Palette.info
                        Box(
                            Modifier.clip(RoundedCornerShape(Radii.PILL.dp))
                                .background(bg).padding(horizontal = 4.dp, vertical = 1.dp)
                        ) { Text(label, color = fg, fontSize = Type.TINY, maxLines = 1) }
                        Spacer(Modifier.width(5.dp))
                    } else if (compact && overdue) {
                        Box(
                            Modifier.clip(RoundedCornerShape(Radii.PILL.dp))
                                .background(DangerRed.copy(alpha = 0.12f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) { Text("已逾期", color = DangerRed, fontSize = Type.TINY) }
                        Spacer(Modifier.width(5.dp))
                    }
                    if (showCategoryPill) {
                        Box(
                            Modifier.clip(RoundedCornerShape(Radii.PILL.dp))
                                .background(cs.color.copy(alpha = 0.12f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) { Text(cs.name, color = cs.color, fontSize = Type.TINY, maxLines = 1) }
                    } else if (!compact) {
                        CategoryIcon(cs.symbol, InkMuted, Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(cs.name, color = InkMuted, fontSize = Type.TINY, maxLines = 1)
                    }
                    if (subProgress.isNotBlank()) {
                        if (hasDate || showCategoryPill || !compact) Spacer(Modifier.width(5.dp))
                        Text(subProgress, color = AccentIndigo, fontSize = Type.TINY,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
        if (!multiSelect) {
            Spacer(Modifier.width(4.dp))
            StarMark(todo.pinned) { cb.pin(todo) }
        }
        }
        if (showKids) SubtaskRows(todo.id, multiSelect, selectedIds, cb)
        }
    }
    }
}

/** 各视图通用的分项缩进行：勾选框直接生效，标题带划掉动画 */
@Composable
private fun SubtaskRows(
    parentId: String,
    multiSelect: Boolean,
    selectedIds: Set<String>,
    cb: RowCallbacks,
    compact: Boolean = true
) {
    val kids = LocalAllTodos.current.filter { it.parentId == parentId }.sortedWith(
        compareBy<Todo> { it.done }.thenBy { it.order ?: Int.MAX_VALUE }.thenBy { it.createdAt }
    )
    if (kids.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(start = if (compact) 30.dp else 36.dp, end = 12.dp, bottom = 4.dp)) {
        kids.sortedWith(compareBy<Todo> { it.done }.thenBy { it.order ?: Int.MAX_VALUE }
            .thenBy { it.createdAt }).forEach { k ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (multiSelect) RoundSelectBox(k.id in selectedIds) { cb.toggleSelect(k.id) }
                else RoundCheckBox(k.done) { cb.toggle(k) }
                Spacer(Modifier.width(8.dp))
                Text(
                    k.title,
                    color = if (k.done) InkMuted else InkSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).strikeThrough(k.done).safeClickable(
                        onClick = if (multiSelect) ({ cb.toggleSelect(k.id) }) else ({ cb.detail(k) })
                    )
                )
            }
        }
    }
}

/** 星标页分类卡片：淡分类色头 + 彩色图标 + 黑白文字，与原 App 平面卡融合 */
@Composable
private fun CategoryCard(
    style: CategoryStyle,
    headerRight: String,
    items: List<Todo>,
    today: String,
    cb: RowCallbacks,
    multiSelect: Boolean,
    selectedIds: Set<String>,
    headerClickable: Boolean = false,
    onHeader: () -> Unit = {},
    onAdd: () -> Unit,
    /** 瀑布流概览每卡最多组合多少行，超出给下钻入口，避免一次性组合全量待办 */
    maxItems: Int = 6
) {
    if (items.isEmpty()) {
        // ★空分类压成一行矮卡：点行筛选、点右侧圆形加号直接归入该分类，不再占整屏空白
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(Radii.SUB.dp))
                .flatCard(veil = 0.55f, dark = LocalIsDark.current)
                .then(if (headerClickable) Modifier.safeClickable { onHeader() } else Modifier)
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIcon(style.symbol, style.color, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(style.name, color = Ink, fontSize = Type.LABEL, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text("0 项", color = InkMuted, fontSize = Type.TINY)
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(24.dp).clip(CircleShape)
                    .background(style.color.copy(alpha = 0.12f))
                    .safeClickable(onClickLabel = "添加到${style.name}", onClick = onAdd),
                contentAlignment = Alignment.Center
            ) { Text("＋", color = style.color, fontSize = Type.LABEL) }
        }
        return
    }
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(Radii.SUB.dp))
            .flatCard(veil = 0.55f, dark = LocalIsDark.current)
    ) {
        Row(
            Modifier.fillMaxWidth()
                .background(style.color.copy(alpha = 0.12f))
                .then(if (headerClickable) Modifier.safeClickable { onHeader() } else Modifier)
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIcon(style.symbol, style.color, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(style.name, color = Ink, fontSize = Type.LABEL, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text(headerRight, color = InkSecondary, fontSize = Type.TINY)
        }
        Column(Modifier.padding(vertical = 2.dp)) {
            items.take(maxItems).forEachIndexed { idx, t ->
                if (idx > 0) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                        .height(1.dp).background(InkMuted.copy(alpha = 0.10f)))
                }
                // ★分类卡显示短日期胶囊（今天 / N日，逾期红），不再把正常截止日期全藏掉
                CardTaskLine(t, today, DateTag.SHORT, true, true,
                    multiSelect, t.id in selectedIds, cb, showKids = true, selectedIds = selectedIds)
            }
            if (items.size > maxItems) {
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(Radii.INPUT.dp))
                        .background(style.color.copy(alpha = 0.08f))
                        .then(if (headerClickable) Modifier.safeClickable { onHeader() } else Modifier)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("还有 ${items.size - maxItems} 项 · 点卡头筛选",
                        color = style.color, fontSize = Type.TINY)
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp)
                .clip(RoundedCornerShape(Radii.INPUT.dp))
                .background(style.color.copy(alpha = 0.10f))
                .safeClickable { onAdd() }
                .padding(vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("添加待办", color = style.color, fontSize = Type.CAPTION, fontWeight = FontWeight.Medium)
        }
    }
}

/** 通用平面白卡头：淡色标签 + 右侧计数 + 圆形添加钮；标签可点则下钻 */
@Composable
private fun CardHeader(
    label: String,
    labelColor: Color,
    rightText: String = "",
    onLabelClick: (() -> Unit)? = null,
    onAdd: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .background(labelColor.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val chip = Modifier.clip(RoundedCornerShape(Radii.PILL.dp))
            .background(labelColor.copy(alpha = 0.22f))
            .then(if (onLabelClick != null) Modifier.safeClickable { onLabelClick() } else Modifier)
            .padding(horizontal = 7.dp, vertical = 3.dp)
        Box(chip) { Text(label, color = labelColor, fontSize = Type.TINY, fontWeight = FontWeight.Bold) }
        if (rightText.isNotBlank()) {
            Spacer(Modifier.width(6.dp))
            Text(rightText, color = InkMuted, fontSize = Type.TINY)
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(24.dp).clip(CircleShape)
                .background(labelColor.copy(alpha = 0.12f))
                .safeClickable(onClickLabel = "添加待办", onClick = onAdd),
            contentAlignment = Alignment.Center
        ) { Text("＋", color = labelColor, fontSize = Type.LABEL) }
    }
}

@Composable
private fun thinDivider(): Modifier {
    val line = InkMuted.copy(alpha = 0.10f)
    return Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(line)
}

/** 分段控件：周 / 月 / 年 / 全部 */
@Composable
private fun PlanSeg(current: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp))
            .glassStatic(corner = 12, veil = 0f, flat = true)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        listOf("week" to "周", "month" to "月", "year" to "年", "all" to "全部").forEach { (key, label) ->
            val selected = current == key
            Box(
                Modifier
                    .then(if (selected) Modifier.glassStatic(corner = 9, veil = 0f, flat = true,
                        pressed = false) else Modifier)
                    .safeClickable { onSelect(key) }
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(label, color = if (selected) AccentIndigo else InkSecondary,
                    fontSize = Type.LABEL, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

/** LazyColumn 里的一行任务：每行一张平面卡，与原 App TodoRow 同材质，按需组合 */
@Composable
private fun LazyTaskRow(
    todo: Todo, today: String, dateTag: DateTag, showCategoryPill: Boolean,
    compact: Boolean, multiSelect: Boolean, selectedIds: Set<String>, cb: RowCallbacks,
    itemModifier: Modifier = Modifier
) {
    val vanishState = LocalVanish.current?.stateFor(todo.id)
    Column(
        itemModifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp)
            .then(if (vanishState != null)
                Modifier.fadeOutTinted(vanishState,
                    LocalVanish.current?.tintFor(todo.id) ?: Color(0xFFFF5A5F))
            else Modifier)
            .clip(RoundedCornerShape(Radii.SUB.dp))
            .flatCard(veil = 0.55f, dark = LocalIsDark.current)
    ) {
        CardTaskLine(todo, today, dateTag, showCategoryPill, compact,
            multiSelect, todo.id in selectedIds, cb, applyVanish = false)
        // ★各视图统一的分项缩进行：可直接勾选完成框、点标题看详情
        SubtaskRows(todo.id, multiSelect, selectedIds, cb, compact)
    }
}

@Composable
private fun LazySectionHeader(
    label: String, labelColor: Color, rightText: String,
    onLabelClick: (() -> Unit)? = null, onAdd: () -> Unit
) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(Radii.SUB.dp))
            .flatCard(veil = 0.55f, dark = LocalIsDark.current)
    ) {
        CardHeader(label, labelColor, rightText, onLabelClick, onAdd)
    }
}

/** 星标页：分类胶囊 + 两列分类卡片瀑布流（LazyColumn 按需组合） */
@Composable
private fun StarPage(
    todos: List<Todo>,
    categoryOn: Boolean,
    today: String,
    cb: RowCallbacks,
    listState: LazyListState,
    multiSelect: Boolean,
    selectedIds: Set<String>,
    onExitMulti: () -> Unit,
    onAdd: (String?) -> Unit,
    resetTick: Int = 0
) {
    var selectedCategory by remember { mutableStateOf("") }
    LaunchedEffect(categoryOn) { if (!categoryOn) selectedCategory = "" }
    // 点底栏星标按钮：退出分类下钻，回到显示全部分类的最上层
    LaunchedEffect(resetTick) { if (resetTick > 0) selectedCategory = "" }
    LaunchedEffect(ACTIVE_STYLES) {
        if (selectedCategory.isNotBlank() && ACTIVE_STYLES.none { it.name == selectedCategory }) {
            selectedCategory = ""
        }
    }
    // ★sorted 引用稳定（derivedStateOf），按 todos 缓存分组，切页/滚动零重算
    val cats = ACTIVE_STYLES
    val active = remember(todos, cats) { todos.filter { !it.done } }
    // ★byCat 依赖 cats：云端同步改了分类定义而 todos 未变时，也必须重新分组，
    //   否则被删分类下的待办会继续留在旧分组里（缓存的是旧 ACTIVE_STYLES 的归属）
    val byCat = remember(todos, cats) { active.groupBy { it.cardCategory() } }
    val doneByCat = remember(todos, cats) { todos.filter { it.done }.groupBy { it.cardCategory() } }

    Column(Modifier.fillMaxSize()) {
        if (categoryOn) {
            Row(
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                cats.forEach { cs ->
                    val on = selectedCategory == cs.name
                    Row(
                        Modifier.clip(RoundedCornerShape(Radii.BUTTON.dp))
                            .background(cs.color.copy(alpha = if (on) 0.22f else 0.10f))
                            .then(if (on) Modifier.border(1.dp, cs.color.copy(alpha = 0.5f),
                                RoundedCornerShape(Radii.BUTTON.dp)) else Modifier)
                            .safeClickable { onExitMulti(); selectedCategory = if (on) "" else cs.name }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIcon(cs.symbol, cs.color, Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(cs.name, color = if (on) cs.color else Ink,
                            fontSize = Type.TINY, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).then(LocalCardReorderModifier.current),
            state = listState,
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            if (categoryOn) {
                val cs = cats.firstOrNull { it.name == selectedCategory }
                if (cs != null) {
                    // 分类筛选态：逐条懒加载，61 条也不会一次全组合
                    val list = byCat[cs.name].orEmpty()
                    val doneCnt = doneByCat[cs.name].orEmpty().size
                    item(key = "cat-head-${cs.name}") {
                        LazySectionHeader(cs.name, cs.color, "${list.size}/${list.size + doneCnt}",
                            onLabelClick = { onExitMulti(); selectedCategory = "" },
                            onAdd = { onAdd(cs.name) })
                    }
                    items(list, key = { it.id }) { t ->
                        LazyTaskRow(t, today, DateTag.SHORT, true, false, multiSelect, selectedIds, cb,
                            itemModifier = Modifier.animateItem())
                    }
                    if (list.isEmpty()) {
                        item(key = "cat-empty-${cs.name}") {
                            Text("此分类暂无未完成待办", color = InkMuted, fontSize = Type.CAPTION,
                                modifier = Modifier.padding(start = 24.dp, top = 8.dp))
                        }
                    }
                } else {
                    // 两列瀑布流概览：每卡最多 8 条，超出点卡头下钻筛选
                    item(key = "waterfall") {
                        val colHeights = intArrayOf(0, 0)
                        val colItems = listOf(ArrayList<CategoryStyle>(), ArrayList<CategoryStyle>())
                        cats.forEach { c ->
                            val cnt = byCat[c.name].orEmpty().size
                            val est = if (cnt == 0) 48 else 36 + minOf(cnt, 6) * 56 + 46
                            val target = if (colHeights[0] <= colHeights[1]) 0 else 1
                            colItems[target].add(c)
                            colHeights[target] += est + 10
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            colItems.forEach { column ->
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    column.forEach { c ->
                                        val list = byCat[c.name].orEmpty()
                                        val doneCnt = doneByCat[c.name].orEmpty().size
                                        CategoryCard(c, "${list.size}/${list.size + doneCnt} >", list, today, cb,
                                            multiSelect, selectedIds, headerClickable = true,
                                            onHeader = { onExitMulti(); selectedCategory = c.name },
                                            onAdd = { onAdd(c.name) }, maxItems = 6)
                                    }
                                }
                            }
                        }
                        if (active.isEmpty()) {
                            Text("还没有待办，点底栏右上的 ＋ 添加第一条", color = InkMuted,
                                fontSize = Type.CAPTION, modifier = Modifier.padding(top = 16.dp, start = 20.dp))
                        }
                    }
                }
            } else {
                val pinned = active.filter { it.pinned }
                val others = active.filter { !it.pinned }
                item(key = "head-star") {
                    LazySectionHeader("星标", AccentIndigo, "${pinned.size} 项", onAdd = { onAdd(null) })
                }
                items(pinned, key = { it.id }) { t ->
                    LazyTaskRow(t, today, DateTag.SHORT, false, false, multiSelect, selectedIds, cb,
                        itemModifier = Modifier.animateItem())
                }
                item(key = "head-other") {
                    LazySectionHeader("其他待办", Palette.blue, "${others.size} 项", onAdd = { onAdd(null) })
                }
                items(others, key = { it.id }) { t ->
                    LazyTaskRow(t, today, DateTag.SHORT, false, false, multiSelect, selectedIds, cb,
                        itemModifier = Modifier.animateItem())
                }
                if (active.isEmpty()) {
                    item(key = "star-empty") {
                        Text("还没有待办，点底栏右上的 ＋ 添加第一条", color = InkMuted,
                            fontSize = Type.CAPTION, modifier = Modifier.padding(start = 24.dp, top = 8.dp))
                    }
                }
            }
        }
    }
}

/** 计划页：周 / 月 / 年 / 全部（LazyColumn 按需组合） */
@Composable
private fun PlanPage(
    todos: List<Todo>,
    today: String,
    cb: RowCallbacks,
    listState: LazyListState,
    multiSelect: Boolean,
    selectedIds: Set<String>,
    onAdd: (String?, String?) -> Unit,
    onSelectTab: (String) -> Unit,
    resetTick: Int = 0
) {
    var mode by remember { mutableStateOf("week") }
    var anchor by remember { mutableStateOf(LocalDate.now()) }
    var selectedDay by remember { mutableStateOf(LocalDate.now()) }
    // 点底栏计划按钮：回到周视图顶层（取消月/年/日下钻）
    LaunchedEffect(resetTick) {
        if (resetTick > 0) {
            mode = "week"
            anchor = LocalDate.now()
            selectedDay = LocalDate.now()
        }
    }
    val active = remember(todos) { todos.filter { !it.done } }
    val overdueCnt = remember(todos, today) {
        active.count { isValidDate(it.due) && it.due < today }
    }
    LaunchedEffect(mode) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
            listState.scrollToItem(0)
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.End) {
            PlanSeg(mode) { m ->
                mode = m
                if (m == "month") selectedDay = anchor
            }
        }
        val wf = WeekFields.of(Locale.CHINA)
        val sub = when (mode) {
            "week" -> {
                val mon = anchor.with(DayOfWeek.MONDAY)
                val sun = mon.plusDays(6)
                "${mon.get(wf.weekOfWeekBasedYear())}周 · ${mon.monthValue}月${mon.dayOfMonth}日–${sun.monthValue}月${sun.dayOfMonth}日"
            }
            "month" -> "${anchor.year}年${anchor.monthValue}月"
            "year" -> "${anchor.year}年"
            else -> "全部待办"
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(sub, color = Ink, fontSize = Type.H3, fontWeight = FontWeight.Bold)
                    if (mode == "year") {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(Radii.PILL.dp))
                                .glassStatic(corner = Radii.PILL, veil = 0.25f, flat = true)
                                .safeClickable { onSelectTab("done") }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) { Text("已完成", color = InkMuted, fontSize = Type.TINY) }
                    }
                }
                Row {
                    if (mode != "year") {
                        Text("${anchor.year}年", color = InkMuted, fontSize = Type.TINY)
                    }
                    if (overdueCnt > 0) {
                        if (mode != "year") Spacer(Modifier.width(8.dp))
                        Text("过期 $overdueCnt", color = DangerRed, fontSize = Type.TINY)
                    }
                }
            }
            if (mode != "all") {
                fun shift(delta: Long) {
                    val next = when (mode) {
                        "week" -> anchor.plusWeeks(delta)
                        "month" -> anchor.plusMonths(delta)
                        else -> anchor.plusYears(delta)
                    }
                    anchor = next
                    if (mode == "month") {
                        val ym = YearMonth.of(next.year, next.monthValue)
                        // ★按「日」clamp 到目标月，不能 minOf 两个 LocalDate（会跨月错位）
                        selectedDay = ym.atDay(minOf(selectedDay.dayOfMonth, ym.lengthOfMonth()))
                    }
                }
                Box(Modifier.size(34.dp).glassStatic(corner = 9, veil = 0.30f, flat = true)
                    .safeClickable { shift(-1) }, contentAlignment = Alignment.Center) {
                    Text("‹", color = Ink, fontSize = Type.H3)
                }
                Spacer(Modifier.width(6.dp))
                Box(Modifier.glassStatic(corner = 9, veil = 0.30f, flat = true)
                    .safeClickable { anchor = LocalDate.now(); selectedDay = LocalDate.now() }
                    .padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(if (mode == "year") "今年" else "今天", color = Ink, fontSize = Type.TINY)
                }
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(34.dp).glassStatic(corner = 9, veil = 0.30f, flat = true)
                    .safeClickable { shift(1) }, contentAlignment = Alignment.Center) {
                    Text("›", color = Ink, fontSize = Type.H3)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).then(LocalCardReorderModifier.current),
            state = listState,
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            when (mode) {
                "week" -> item(key = "week") {
                    WeekList(anchor, todos, today, cb, multiSelect, selectedIds, onAdd,
                        onOpenDay = { d -> mode = "month"; anchor = d; selectedDay = d })
                }
                "month" -> {
                    item(key = "month-grid") {
                        MonthCalendarGrid(anchor, selectedDay, todos, today,
                            onSelectDay = { d -> selectedDay = d; anchor = d })
                    }
                    val ds = selectedDay.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    val dayList = todos.filter { it.due == ds }
                    item(key = "month-head") {
                        val fest = Festivals.of(selectedDay)
                        LazySectionHeader(
                            "${selectedDay.monthValue}月${selectedDay.dayOfMonth}日" +
                                if (fest.isNotBlank()) " · $fest" else "",
                            AccentIndigo, "${dayList.size} 项", onAdd = { onAdd(null, ds) })
                    }
                    if (dayList.isEmpty()) {
                        item(key = "month-empty") {
                            Text("这一天没有待办", color = InkMuted, fontSize = Type.CAPTION,
                                modifier = Modifier.padding(start = 24.dp, top = 8.dp))
                        }
                    } else {
                        items(dayList, key = { it.id }) { t ->
                            LazyTaskRow(t, today, DateTag.NONE, true, false, multiSelect, selectedIds, cb,
                            itemModifier = Modifier.animateItem())
                        }
                    }
                }
                "year" -> item(key = "year") {
                    YearWaterfall(anchor, todos, today, cb, multiSelect, selectedIds, onAdd,
                        onOpenMonth = { m ->
                            mode = "month"
                            anchor = LocalDate.of(anchor.year, m, 1)
                            selectedDay = anchor
                        })
                }
                else -> {
                    val undated = todos.filter { it.due.isBlank() }
                    val dated = todos.filter { it.due.isNotBlank() }
                    item(key = "all-head-1") {
                        LazySectionHeader("未设日期", Palette.blue, "${undated.size} 项",
                            onAdd = { onAdd(null, null) })
                    }
                    items(undated, key = { it.id }) { t ->
                        LazyTaskRow(t, today, DateTag.NONE, false, false, multiSelect, selectedIds, cb,
                        itemModifier = Modifier.animateItem())
                    }
                    item(key = "all-head-2") {
                        LazySectionHeader("按日期", Palette.teal, "${dated.size} 项",
                            onAdd = { onAdd(null, null) })
                    }
                    items(dated, key = { it.id }) { t ->
                        LazyTaskRow(t, today, DateTag.FULL, false, false, multiSelect, selectedIds, cb,
                        itemModifier = Modifier.animateItem())
                    }
                }
            }
        }
    }
}

/**
 * 周视图：一张周卡 7 行，一屏看全周。
 * 每天：星期胶囊 + 日期 + 任务（最多 3 条）+ 圆形加号；当天行淡靛蓝底高亮。
 */
@Composable
private fun WeekList(
    anchor: LocalDate,
    todos: List<Todo>,
    today: String,
    cb: RowCallbacks,
    multiSelect: Boolean,
    selectedIds: Set<String>,
    onAdd: (String?, String?) -> Unit,
    onOpenDay: (LocalDate) -> Unit
) {
    val mon = anchor.with(DayOfWeek.MONDAY)
    val dayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)
        .clip(RoundedCornerShape(Radii.SUB.dp))
        .flatCard(veil = 0.55f, dark = LocalIsDark.current)) {
        (0..6).forEach { idx ->
            val d = mon.plusDays(idx.toLong())
            val ds = d.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val dayAll = todos.filter { it.due == ds }
            val isToday = ds == today
            // ★2026-12-30 去掉今天整行深色底（深色主题下像一块脏色片，且把卡片圆角切断）；
            //   改为日期旁一个小「今天」胶囊标记，其余与别的天一致
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(Radii.PILL.dp))
                            .background(DAY_COLORS[idx].copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) { Text(dayNames[idx], color = DAY_COLORS[idx], fontSize = Type.TINY, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(6.dp))
                    Text("${d.dayOfMonth}日", color = if (isToday) AccentIndigo else InkMuted,
                        fontSize = Type.TINY,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
                    if (isToday) {
                        Spacer(Modifier.width(5.dp))
                        Box(Modifier.clip(RoundedCornerShape(Radii.PILL.dp))
                            .background(AccentIndigo.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)) {
                            Text("今天", color = AccentIndigo, fontSize = Type.MICRO, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (dayAll.isNotEmpty()) {
                        Text("${dayAll.size} 项", color = InkMuted, fontSize = Type.TINY)
                        Spacer(Modifier.width(6.dp))
                    }
                    Box(
                        Modifier.size(24.dp).clip(CircleShape)
                            .background(DAY_COLORS[idx].copy(alpha = 0.12f))
                            .safeClickable(onClickLabel = "添加待办", onClick = { onAdd(null, ds) }),
                        contentAlignment = Alignment.Center
                    ) { Text("＋", color = DAY_COLORS[idx], fontSize = Type.LABEL) }
                }
                if (dayAll.isNotEmpty()) {
                    Column(Modifier.padding(bottom = 4.dp)) {
                        dayAll.take(3).forEachIndexed { i, t ->
                            if (i > 0) Box(thinDivider())
                            CardTaskLine(t, today, DateTag.NONE, false, true,
                                multiSelect, t.id in selectedIds, cb, showKids = true, selectedIds = selectedIds)
                        }
                        if (dayAll.size > 3) {
                            Text("还有 ${dayAll.size - 3} 项 · 点开查看", color = AccentIndigo,
                                fontSize = Type.TINY,
                                modifier = Modifier.padding(start = 36.dp, top = 2.dp)
                                    .safeClickable { onOpenDay(d) })
                        }
                    }
                }
                if (idx < 6) Box(thinDivider())
            }
        }
    }
}

/**
 * 年视图：12 个月按估算高度贪心分列，消除左列空月卡下方的大片空白。
 * 空月份卡压成一行淡色胶囊头，有任务卡最多 2 条 + 下钻提示。
 */
@Composable
private fun YearWaterfall(
    anchor: LocalDate,
    todos: List<Todo>,
    today: String,
    cb: RowCallbacks,
    multiSelect: Boolean,
    selectedIds: Set<String>,
    onAdd: (String?, String?) -> Unit,
    onOpenMonth: (Int) -> Unit
) {
    val byMonth = (1..12).associate { m ->
        val prefix = String.format("%04d-%02d", anchor.year, m)
        m to todos.filter { it.due.startsWith(prefix) }
    }
    val heights = intArrayOf(0, 0)
    val cols = listOf(ArrayList<Int>(), ArrayList<Int>())
    (1..12).forEach { m ->
        val cnt = byMonth[m].orEmpty().size
        val est = if (cnt == 0) 44 else 44 + minOf(cnt, 2) * 56 + (if (cnt > 2) 18 else 0)
        val target = if (heights[0] <= heights[1]) 0 else 1
        cols[target].add(m)
        heights[target] += est + 10
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        cols.forEach { months ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                months.forEach { m ->
                    val prefix = String.format("%04d-%02d", anchor.year, m)
                    val list = byMonth[m].orEmpty()
                    val tint = MONTH_COLORS[m - 1]
                    Column(Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(Radii.SUB.dp))
                        .flatCard(veil = 0.55f, dark = LocalIsDark.current)) {
                        CardHeader("${m}月", tint, "${list.size} 项",
                            onLabelClick = { onOpenMonth(m) },
                            onAdd = { onAdd(null, prefix + "-01") })
                        if (list.isNotEmpty()) {
                            Column(Modifier.padding(bottom = 2.dp)) {
                                list.take(2).forEachIndexed { i, t ->
                                    if (i > 0) Box(thinDivider())
                                    CardTaskLine(t, today, DateTag.SHORT_RED, false, true,
                                        multiSelect, t.id in selectedIds, cb, showKids = true, selectedIds = selectedIds)
                                }
                                if (list.size > 2) {
                                    Text("还有 ${list.size - 2} 项 · 点月份查看", color = InkMuted,
                                        fontSize = Type.TINY,
                                        modifier = Modifier.padding(start = 10.dp, top = 2.dp)
                                            .safeClickable { onOpenMonth(m) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 月视图日历网格（补齐完整 7 列，跨月灰字可点） */
@Composable
private fun MonthCalendarGrid(
    anchor: LocalDate,
    selectedDay: LocalDate,
    todos: List<Todo>,
    today: String,
    onSelectDay: (LocalDate) -> Unit
) {
    val ym = YearMonth.of(anchor.year, anchor.monthValue)
    val first = ym.atDay(1)
    val leading = (first.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val rows = (leading + ym.lengthOfMonth() + 6) / 7
    val cells = (0 until rows * 7).map { i ->
        val offset = i - leading
        if (offset < 0) null else first.plusDays(offset.toLong())
    }
    val byDate = todos.groupBy { it.due }

    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { w ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(w, color = InkMuted, fontSize = Type.TINY)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(InkMuted.copy(alpha = 0.12f)))
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val d = cells.getOrNull(r * 7 + c)
                    Column(Modifier.weight(1f).heightIn(min = 54.dp)
                        .safeClickable { if (d != null) onSelectDay(d) }
                        .padding(horizontal = 2.dp, vertical = 3.dp),
                        horizontalAlignment = Alignment.Start) {
                        if (d != null) {
                            val sel = d == selectedDay
                            val inMonth = d.year == anchor.year && d.month == anchor.month
                            Box(
                                Modifier.clip(CircleShape)
                                    .background(if (sel) AccentIndigo else Color.Transparent)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text("${d.dayOfMonth}",
                                    color = when {
                                        sel -> Color.White
                                        !inMonth -> InkMuted.copy(alpha = 0.5f)
                                        d.format(DateTimeFormatter.ISO_LOCAL_DATE) == today -> AccentIndigo
                                        else -> Ink
                                    },
                                    fontSize = Type.CAPTION,
                                    fontWeight = if (sel || d.format(DateTimeFormatter.ISO_LOCAL_DATE) == today) FontWeight.Bold else FontWeight.Normal)
                            }
                            val fest = Festivals.of(d)
                            if (fest.isNotBlank()) {
                                Text(
                                    fest,
                                    color = if (sel) Color.White else AccentIndigo,
                                    fontSize = Type.MICRO,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 2.dp)
                                )
                            }
                            val dayTasks = byDate[d.format(DateTimeFormatter.ISO_LOCAL_DATE)].orEmpty()
                            if (dayTasks.isNotEmpty()) {
                                Row(
                                    Modifier.padding(start = 2.dp, top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    dayTasks.take(3).forEach { t ->
                                        Box(Modifier.size(6.dp).clip(CircleShape)
                                            .background(t.cardStyle().color))
                                    }
                                    if (dayTasks.size > 3) {
                                        Text("+${dayTasks.size - 3}", color = InkMuted, fontSize = Type.MICRO)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(InkMuted.copy(alpha = 0.10f)))
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** 已完成页（LazyColumn 逐条懒加载） */
@Composable
private fun DonePage(
    todos: List<Todo>,
    today: String,
    cb: RowCallbacks,
    listState: LazyListState,
    multiSelect: Boolean,
    selectedIds: Set<String>
) {
    val done = todos.filter { it.done }
    LazyColumn(
        Modifier.fillMaxSize().then(LocalCardReorderModifier.current),
        state = listState,
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        if (done.isEmpty()) {
            item(key = "done-empty") {
                Text("还没有已完成的事项", color = InkMuted, fontSize = Type.CAPTION,
                    modifier = Modifier.padding(start = 24.dp, top = 36.dp))
            }
        } else {
            items(done, key = { it.id }) { t ->
                LazyTaskRow(t, today, DateTag.FULL, false, false, multiSelect, selectedIds, cb,
                        itemModifier = Modifier.animateItem())
            }
        }
    }
}

/** 卡片视图内容层 —— 只换布局，不换设计语言；全部页面用 LazyColumn 按需组合 */
@Composable
fun CardViewContent(
    todos: List<Todo>,
    allTodos: List<Todo> = todos,
    categories: List<CategoryDef>,
    categoryOn: Boolean,
    tab: String,
    /** 底栏按钮点击计数：变化即重置该页下钻状态（分类筛选 / 计划周月年） */
    resetTick: Int = 0,
    cb: RowCallbacks,
    scrollState: LazyListState,
    multiSelect: Boolean,
    selectedIds: Set<String>,
    onExitMulti: () -> Unit,
    onAdd: (String?, String?) -> Unit,
    onSelectTab: (String) -> Unit,
    onMoveTodo: (String, String) -> Unit = { _, _ -> },
    onCommitReorder: () -> Unit = {},
    vanish: VanishCoordinator? = null
) {
    ACTIVE_STYLES = stylesOf(categories)
    // ★不能用 remember{} 无 key 捕获 todos：调用方传的是过滤后的新 List，
    //   启动首帧为空会被永久缓存，导致数据加载后仍显示 0 项（2026-12-30 修复）
    val sorted = sortTodos(todos)
    // 不用 remember：App 跨零点常驻时「今天」必须跟着变，否则计划页会停在昨天
    val today = java.time.LocalDate.now().toString()
    // ★卡片视图长按拖拽排序：挂在各页 LazyColumn 上（坐标系才能与 visibleItemsInfo 对齐）
    val draggingId = remember { mutableStateOf<String?>(null) }
    val reorderModifier = Modifier.longPressTodoReorder(
        listState = scrollState,
        draggingId = draggingId,
        validIds = sorted.map { it.id },
        onMove = { a, b -> onMoveTodo(a, b) },
        onCommit = { onCommitReorder() }
    )
    // ★去掉左右滑切页，避免与行内滑动删除/完成误触；切页统一走底栏
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalAllTodos provides allTodos,
            LocalVanish provides vanish,
            LocalCardReorderModifier provides reorderModifier
        ) {
        Column(
            Modifier.fillMaxSize()
                .statusBarsPadding()
                .padding(top = 74.dp)
        ) {
            when (tab) {
                "plan" -> PlanPage(sorted, today, cb, scrollState, multiSelect, selectedIds,
                    onAdd, onSelectTab, resetTick)
                "done" -> DonePage(sorted, today, cb, scrollState, multiSelect, selectedIds)
                else -> StarPage(sorted, categoryOn, today, cb, scrollState,
                    multiSelect, selectedIds, onExitMulti, onAdd = { onAdd(it, null) },
                    resetTick = resetTick)
            }
        }
        }
    }
}
