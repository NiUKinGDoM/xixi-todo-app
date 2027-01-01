package com.xixi.todo.nativeapp.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import com.xixi.todo.nativeapp.data.ReminderReceiver
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.Alignment
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xixi.todo.nativeapp.ui.liquid.glassStatic

import com.xixi.todo.nativeapp.data.Categories
import com.xixi.todo.nativeapp.data.CategoryDef
import com.xixi.todo.nativeapp.data.Todo
import com.xixi.todo.nativeapp.data.TodoStore
import com.xixi.todo.nativeapp.data.TodoSync
import com.xixi.todo.nativeapp.data.ReminderScheduler
import com.xixi.todo.nativeapp.data.Prefs
import com.xixi.todo.nativeapp.ui.theme.ThemePrefs
import com.xixi.todo.nativeapp.ui.theme.Ink
import com.xixi.todo.nativeapp.ui.theme.Type
import com.xixi.todo.nativeapp.ui.theme.InkMuted
import com.xixi.todo.nativeapp.ui.theme.InkSecondary
import com.xixi.todo.nativeapp.ui.theme.AccentIndigo
import com.xixi.todo.nativeapp.ui.theme.Palette
import com.xixi.todo.nativeapp.ui.theme.Radii
import com.xixi.todo.nativeapp.ui.theme.LocalIsDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PRIORITIES = listOf("high", "medium", "low")
private val PRIORITY_LABELS = listOf("高", "中", "低")
private val REPEATS = listOf("none", "daily", "weekday", "weekly", "monthly", "yearly")
private val REPEAT_LABELS = listOf("不重复", "每天", "工作日", "每周", "每月", "每年")

@Composable
private fun dialogScope(onDismiss: () -> Unit, content: @Composable () -> Unit) {
        // 表单弹窗统一用 LG 宽度档（0.92），不再各写各的
    GlassOverlay(
        onDismiss = onDismiss,
        maxWidthFraction = com.xixi.todo.nativeapp.ui.theme.DialogSize.LG,
        bottomClose = false, content = content
    )
}

@Composable
fun AddDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String, String, String, String, String, String) -> Unit,
    categoryOn: Boolean = false,
    initialCategory: String = "",
    initialDue: String = "",
    categories: List<CategoryDef> = Categories.DEFAULT,
    parentTitle: String = "",
    /** 可归属的大项（未完成、本身不是分项）；选一个即把新待办建成它的分项 */
    parents: List<Todo> = emptyList(),
    initialParentId: String = "",
    /** 当前输入是总任务，点「＋ 添加分项」时：先建总任务，再进入给它加分项的模式 */
    onAddWithSubtask: (String, String, String, String, String, String, String) -> Unit = { _, _, _, _, _, _, _ -> },
    /** 外部请求进入的分项归属（如刚创建完总任务） */
    intentParentId: String = "",
    /** 分项模式下保存一条后保持弹窗打开，支持连续添加多个分项 */
    onAddSubtaskKeepOpen: (String) -> Unit = {}
) {
    var text by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("medium") }
    var due by remember { mutableStateOf(initialDue) }
    var time by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("none") }
    var note by remember { mutableStateOf("") }
    var category by remember {
        mutableStateOf(
            if (categories.any { it.name == initialCategory }) initialCategory
            else categories.first().name
        )
    }
    // 分项归属由「添加分项」按钮 / 详情入口通过 intentParentId 直接进入，
    // 弹窗里不再展示可选归属大项；进入分项模式后只填标题，其余跟随大项
    var parentId by remember { mutableStateOf(initialParentId) }
    var showPicker by remember { mutableStateOf(false) }
    var showRepeat by remember { mutableStateOf(false) }
    LaunchedEffect(intentParentId) {
        // 从「输入总任务 → 点＋添加分项」切过来时，清空总任务文字并进入分项模式
        if (intentParentId.isNotBlank() && intentParentId != parentId) {
            parentId = intentParentId
            text = ""
            showPicker = false
            showRepeat = false
        }
    }

    if (showRepeat) {
        RepeatPickerDialog(REPEAT_LABELS, REPEATS.indexOf(repeat),
            onDismiss = { showRepeat = false },
            onSelect = { repeat = REPEATS[it] })
    }
    if (showPicker) {
        TodoDateTimePicker(
            initialDue = due, initialTime = time,
            onDismiss = { showPicker = false },
            onConfirm = { d, t -> due = d; time = t; showPicker = false }
        )
    }

    dialogScope(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val chosen = parents.firstOrNull { it.id == parentId }
            val isSub = chosen != null || parentId.isNotBlank()
            DialogTitle(if (isSub) "添加分项" else "添加待办")
            Spacer(Modifier.height(10.dp))
            FieldLabel("内容")
            GlassTextField(value = text, onValueChange = { text = it },
                placeholder = if (isSub) "分项要做什么" else "要做什么",
                singleLine = false, minLines = 2, maxLines = 3,
                modifier = Modifier.height(62.dp))

            if (isSub) {
                // ★分项只填任务标题：时间 / 优先级 / 分类 / 重复跟大项走
                Spacer(Modifier.height(14.dp))
                val inheritName = (chosen?.title ?: parentTitle).take(14)
                Box(
                    Modifier.fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.SUB.dp))
                        .background(AccentIndigo.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        "时间、优先级、分类跟随大项" + if (inheritName.isNotBlank()) "「$inheritName」" else "",
                        color = InkSecondary, fontSize = 12.sp, maxLines = 2
                    )
                }
            } else {
                Spacer(Modifier.height(14.dp))
                FieldLabel("优先级")
                segButtons(PRIORITY_LABELS, PRIORITIES.indexOf(priority)) { priority = PRIORITIES[it] }

                if (categoryOn) {
                    Spacer(Modifier.height(14.dp))
                    FieldLabel("分类")
                    CategoryChips(category, categories) { category = it }
                }

                Spacer(Modifier.height(14.dp))
                FieldLabel("截止日期 · 提醒时间")
                // 一个入口打开同一个选择器：日期和时间一次选完，不再拆成两个重复字段
                PickerField(value = listOf(due, time).filter { it.isNotBlank() }.joinToString("  "),
                    placeholder = "选择日期和时间（可不填）") { showPicker = true }

                Spacer(Modifier.height(14.dp))
                FieldLabel("重复")
                PickerField(
                    value = REPEAT_LABELS.getOrElse(REPEATS.indexOf(repeat)) { "不重复" },
                    placeholder = "不重复"
                ) { showRepeat = true }

                Spacer(Modifier.height(14.dp))
                FieldLabel("备注")
                GlassTextField(value = note, onValueChange = { note = it }, placeholder = "补充说明（可不填）",
                    singleLine = false, minLines = 1, maxLines = 2,
                    modifier = Modifier.height(44.dp))
            }

            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(0.78f)) {
                    GlassButton(if (isSub) "完成" else "取消", onClick = onDismiss)
                }
                Spacer(Modifier.width(8.dp))
                if (!isSub) {
                    // ★上面输完总任务后点「＋ 添加分项」：先建总任务，再直接给这个总任务加子任务
                    Box(Modifier.weight(1.24f)) {
                        GlassButton("添加分项", onClick = {
                            if (text.isBlank()) { AppToast.show("内容不能为空"); return@GlassButton }
                            val q = com.xixi.todo.nativeapp.data.QuickInput.parse(
                                text, categories = categories.map { it.name }
                            )
                            onAddWithSubtask(
                                q.title,
                                q.priority.ifBlank { priority },
                                q.due.ifBlank { due.trim() },
                                q.time.ifBlank { time.trim() },
                                if (q.repeat.isNotBlank()) q.repeat else repeat,
                                note.trim(),
                                if (categoryOn) q.category.ifBlank { category } else ""
                            )
                        })
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Box(Modifier.weight(if (isSub) 1.6f else 1.02f)) {
                    GlassButton(if (isSub) "继续添加" else "保存", primary = true, onClick = {
                        if (text.isBlank()) { AppToast.show("内容不能为空"); return@GlassButton }
                        // ★与桌面 addTodo 一致：先做自然语言解析；分项只取解析出的标题，其余继承大项
                        val q = com.xixi.todo.nativeapp.data.QuickInput.parse(
                            text, categories = categories.map { it.name }
                        )
                        if (chosen != null) {
                            if (isSub) {
                                // ★连续添加分项：保存后不清空弹窗，只清内容，可继续加下一条
                                onAddSubtaskKeepOpen(q.title)
                                text = ""
                            } else {
                                onAdd(
                                    q.title, chosen.priority, chosen.due, chosen.time,
                                    chosen.repeat, "", chosen.category, chosen.id
                                )
                            }
                        } else {
                            onAdd(
                                q.title,
                                q.priority.ifBlank { priority },
                                q.due.ifBlank { due.trim() },
                                q.time.ifBlank { time.trim() },
                                if (q.repeat.isNotBlank()) q.repeat else repeat,
                                note.trim(),
                                if (categoryOn) q.category.ifBlank { category } else "",
                                parentId
                            )
                        }
                    })
                }
            }
        }
    }
}

@Composable
fun EditDialog(
    todo: Todo,
    onDismiss: () -> Unit,
    onSave: (Todo) -> Unit,
    onDelete: () -> Unit,
    categoryOn: Boolean = false,
    categories: List<CategoryDef> = Categories.DEFAULT
) {
    var text by remember { mutableStateOf(todo.title) }
    var priority by remember { mutableStateOf(todo.priority) }
    var due by remember { mutableStateOf(todo.due) }
    var time by remember { mutableStateOf(todo.time) }
    var repeat by remember { mutableStateOf(todo.repeat) }
    var note by remember { mutableStateOf(todo.note) }
    var pinned by remember { mutableStateOf(todo.pinned) }
    var category by remember {
        mutableStateOf(categories.firstOrNull { it.name == todo.category }?.name ?: categories.first().name)
    }
    var showPicker by remember { mutableStateOf(false) }
    var showRepeat by remember { mutableStateOf(false) }

    if (showRepeat) {
        RepeatPickerDialog(REPEAT_LABELS, REPEATS.indexOf(repeat),
            onDismiss = { showRepeat = false },
            onSelect = { repeat = REPEATS[it] })
    }
    if (showPicker) {
        TodoDateTimePicker(
            initialDue = due, initialTime = time,
            onDismiss = { showPicker = false },
            onConfirm = { d, t -> due = d; time = t; showPicker = false }
        )
    }

    dialogScope(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            DialogTitle("编辑待办")
            Spacer(Modifier.height(10.dp))
            FieldLabel("内容")
            GlassTextField(value = text, onValueChange = { text = it }, placeholder = "内容",
                singleLine = false, minLines = 3, maxLines = 3,
                modifier = Modifier.height(74.dp))

            Spacer(Modifier.height(14.dp))
            FieldLabel("优先级")
            segButtons(PRIORITY_LABELS, PRIORITIES.indexOf(priority)) { priority = PRIORITIES[it] }

            if (categoryOn) {
                Spacer(Modifier.height(14.dp))
                FieldLabel("分类")
                CategoryChips(category, categories) { category = it }
            }

            Spacer(Modifier.height(14.dp))
            FieldLabel("截止日期 · 提醒时间")
            // 一个入口打开同一个选择器：日期和时间一次选完，不再拆成两个重复字段
            PickerField(value = listOf(due, time).filter { it.isNotBlank() }.joinToString("  "),
                placeholder = "选择日期和时间（可不填）") { showPicker = true }

            Spacer(Modifier.height(14.dp))
            FieldLabel("重复")
            PickerField(
                value = REPEAT_LABELS.getOrElse(REPEATS.indexOf(repeat)) { "不重复" },
                placeholder = "不重复"
            ) { showRepeat = true }

            Spacer(Modifier.height(14.dp))
            FieldLabel("备注")
            GlassTextField(value = note, onValueChange = { note = it }, placeholder = "补充说明（可不填）",
                singleLine = false, minLines = 1, maxLines = 2,
                modifier = Modifier.height(44.dp))

            Spacer(Modifier.height(12.dp))
            GlassButton(if (pinned) "已置顶 · 点击取消" else "置顶这条", onClick = { pinned = !pinned }, primary = pinned)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) { GlassButton("删除", onClick = onDelete) }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    GlassButton("保存", primary = true, onClick = {
                        if (text.isBlank()) { AppToast.show("内容不能为空"); return@GlassButton }
                        onSave(todo.copy(
                            title = text.trim(), priority = priority, due = due.trim(),
                            time = time.trim(), repeat = repeat, note = note.trim(), pinned = pinned,
                            category = if (categoryOn) category else todo.category
                        ))
                    })
                }
            }
        }
    }
}

/* ── 设置页统一组件（分组卡片 + 开关行 + 操作行 + 状态胶囊） ── */

@Composable
private fun SettingSection(
    label: String,
    icon: TodoIcon,
    trailing: String = "",
    expanded: Boolean = true,
    onToggle: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tint = AccentIndigo
    val dark = com.xixi.todo.nativeapp.ui.theme.LocalIsDark.current
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.SUB.dp))
            .flatCard(veil = 0.55f, dark = dark)
    ) {
        // ★标题区用淡靛蓝底 + 底部分隔线，与内容区明确分层；
        //   整行可点开/收起，右侧胶囊与云同步「配置/收起」同款，默认全收起避免设置页过长
        Row(
            Modifier.fillMaxWidth()
                .background(tint.copy(alpha = if (dark) 0.14f else 0.07f))
                .then(if (onToggle != null) Modifier.safeClickable(
                    onClickLabel = "展开或收起$label", onClick = onToggle) else Modifier)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(28.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.INPUT.dp))
                    .background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center
            ) { TodoIcon(icon, null, tint = tint, modifier = Modifier.size(17.dp)) }
            Spacer(Modifier.width(9.dp))
            Text(label, color = Ink, fontSize = Type.LABEL, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (trailing.isNotBlank()) Text(trailing, color = InkMuted, fontSize = Type.TINY, maxLines = 1)
            if (onToggle != null) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.BUTTON.dp))
                        .background(AccentIndigo.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) { Text(if (expanded) "收起" else "展开",
                    color = AccentIndigo, fontSize = Type.TINY, fontWeight = FontWeight.Bold) }
            }
        }
        if (expanded) {
            Box(Modifier.fillMaxWidth().height(1.dp)
                .background(InkMuted.copy(alpha = 0.14f)))
            Column(content = content)
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String = "",
    checked: Boolean,
    icon: TodoIcon? = null,
    onToggle: () -> Unit
) {
    // ★iOS 26 Liquid Glass 开关：玻璃质感滑块 + 拖动拉伸形变 + 松手弹簧吸附（轻微过冲）。
    //   ★「点一下不滑动」根因：graphicsLayer 的 translationX 在设置浮层里不生效（轨道变色但
    //     圆钮不动），现改用与底栏指示器同一套 Modifier.offset { IntOffset } 驱动位移，
    //     graphicsLayer 只做拉伸形变；点击与拖动两条路径都走动画。
    val thumb = remember { Animatable(if (checked) 1f else 0f) }
    val stretch = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    var dragStretch by remember { mutableFloatStateOf(0f) }
    val switchScope = rememberCoroutineScope()
    val switchView = LocalView.current
    val switchSpring = spring<Float>(dampingRatio = 0.55f, stiffness = 300f)
    val travel = with(LocalDensity.current) { 18.dp.toPx() }

    // 外部状态变化（如云同步改设置）也同步圆钮；点击时由 handleToggle 显式跑动画
    LaunchedEffect(checked) {
        if (!dragging) thumb.animateTo(if (checked) 1f else 0f, switchSpring)
    }
    val progress by thumb.asState()
    val shownProgress = if (dragging) dragProgress else progress
    val trackColor = lerp(InkMuted.copy(alpha = 0.30f), AccentIndigo, shownProgress)

    /** 点一下必定滑过去：不依赖 LaunchedEffect 的调度时机 */
    fun handleToggle() {
        val next = !checked
        switchScope.launch { thumb.animateTo(if (next) 1f else 0f, switchSpring) }
        onToggle()
    }

    Row(
        Modifier.fillMaxWidth()
            .safeClickable(onClickLabel = title, onClick = { handleToggle() })
            .semantics(mergeDescendants = true) {
                role = androidx.compose.ui.semantics.Role.Switch
                stateDescription = if (checked) "已开启" else "已关闭"
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Box(
                Modifier.size(26.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.INPUT.dp))
                    .background(AccentIndigo.copy(alpha = 0.10f)), contentAlignment = Alignment.Center
            ) { TodoIcon(icon, null, tint = AccentIndigo, modifier = Modifier.size(15.dp)) }
            Spacer(Modifier.width(9.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = Type.BODY, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = InkMuted, fontSize = Type.TINY)
            }
        }
        Spacer(Modifier.width(10.dp))
        // 圆钮可点可拖：整行只有 Row 上这一层 safeClickable，
        // 滑块上绝不能再挂 clickable（会抢先消费 down，吃掉横向拖动手势）。
        Box(
            Modifier.size(44.dp, 26.dp).clip(CircleShape)
                .background(trackColor)
                .pointerInput(travel) {
                    var startProgress = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            startProgress = if (dragging) dragProgress else thumb.value
                            dragging = true
                            dragProgress = startProgress
                            dragStretch = 0f
                            SafeTap.tap(switchView)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            // 同步 State：滑块立即跟手，拖得越快横向拉伸越明显
                            dragProgress = (startProgress + dragAmount / travel).coerceIn(0f, 1f)
                            dragStretch = (kotlin.math.abs(dragAmount) * 0.022f).coerceIn(0f, 0.30f)
                        },
                        onDragEnd = {
                            val wantOn = dragProgress >= 0.5f
                            // ★同步先清 dragging，保证随后 onToggle 触发的 LaunchedEffect(checked)
                            //   不会被 if (!dragging) 跳过
                            dragging = false
                            switchScope.launch {
                                thumb.snapTo(dragProgress)
                                stretch.snapTo(dragStretch)
                                stretch.animateTo(0f, switchSpring)
                                thumb.animateTo(if (wantOn) 1f else 0f, switchSpring)
                            }
                            if (wantOn != checked) onToggle()
                        },
                        onDragCancel = {
                            dragging = false
                            switchScope.launch {
                                thumb.snapTo(dragProgress)
                                stretch.snapTo(dragStretch)
                                stretch.animateTo(0f, switchSpring)
                                thumb.animateTo(if (checked) 1f else 0f, switchSpring)
                            }
                        }
                    )
                }
                .padding(3.dp)
        ) {
            // 玻璃质感滑块：渐变白 + 顶部高光 + 柔和阴影，低版本自动保持半透明纯色外观
            // ★「点一下不滑动 / 拖着不跟手」最终根因：graphicsLayer 的 translationX 在这个
            //   设置浮层里不生效（实测轨道颜色变了、圆钮纹丝不动）。底栏指示器跟手靠的是
            //   Modifier.offset { IntOffset }，这里换成完全同一套机制，实测生效；
            //   graphicsLayer 只保留拉伸形变。
            Box(
                Modifier.size(20.dp)
                    .offset {
                        IntOffset(
                            (travel * (if (dragging) dragProgress else thumb.value)).roundToInt(),
                            0
                        )
                    }
                    .clip(CircleShape)
                    .semantics { testTag = "switch_thumb_$title" }
                    .shadow(3.dp, CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.12f),
                        spotColor = Color.Black.copy(alpha = 0.18f))
                    .background(Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.98f),
                        0.55f to Color.White.copy(alpha = 0.88f),
                        1f to Color(0xFFE7EEFF).copy(alpha = 0.94f)
                    ))
                    .graphicsLayer {
                        val st = if (dragging) dragStretch else stretch.value
                        scaleX = 1f + st
                        scaleY = 1f - st * 0.42f
                    }
            )
        }
    }
}

@Composable
private fun SettingAction(
    title: String,
    subtitle: String = "",
    icon: TodoIcon? = null,
    badge: String = "",
    badgeTint: Color = AccentIndigo,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .safeClickable(onClickLabel = title, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            // ★与 SettingSwitch / SettingSection 图标完全统一：靛蓝图标 + 淡靛蓝底框；
            //   badgeTint 只管右侧状态徽章（绿=已开启、红=待处理），不再把图标染成杂色
            Box(
                Modifier.size(26.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.INPUT.dp))
                    .background(AccentIndigo.copy(alpha = 0.10f)), contentAlignment = Alignment.Center
            ) { TodoIcon(icon, null, tint = AccentIndigo, modifier = Modifier.size(15.dp)) }
            Spacer(Modifier.width(9.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = Type.BODY, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = InkMuted, fontSize = Type.TINY)
            }
        }
        if (badge.isNotBlank()) {
            Box(
                Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.PILL.dp))
                    .background(badgeTint.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) { Text(badge, color = badgeTint, fontSize = Type.TINY, fontWeight = FontWeight.Medium) }
            Spacer(Modifier.width(6.dp))
        }
        Text("›", color = InkMuted, fontSize = Type.H3)
    }
}

/** 设置页统一玻璃选项弹窗（替代 Material AlertDialog，与「重复」选择器同源） */
@Composable
private fun GlassOptionPicker(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    GlassOverlay(onDismiss = onDismiss, maxWidthFraction = 0.9f) {
        Column {
            DialogTitle(title)
            Spacer(Modifier.height(10.dp))
            options.forEachIndexed { i, label ->
                val on = i == selectedIndex
                Row(
                    Modifier.fillMaxWidth()
                        .glassStatic(corner = Radii.INPUT, flat = true, veil = if (on) 0.3f else 0.12f)
                        .safeClickable {
                            onSelect(i)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, fontSize = 14.sp,
                        color = if (on) AccentIndigo else Ink,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f))
                    if (on) {
                        TodoIcon(TodoIcon.CHECK, "已选", tint = AccentIndigo,
                            modifier = Modifier.size(18.dp))
                    }
                }
                if (i != options.lastIndex) Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/** 设置页：WebDAV 入口自己填。所有网络调用都在 IO 协程，绝不阻塞 UI 线程。 */
@Composable
fun SettingsDialog(
    ctx: Context,
    onDismiss: () -> Unit,
    onClearDone: () -> Unit,
    onSynced: (List<Todo>, Long) -> Unit,
    onCheckUpdate: () -> Unit = {},
    onChangelog: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onNotifyPermission: () -> Unit = {},
    onThemeMode: (String) -> Unit = {},
    onBatteryWhitelist: () -> Unit = {},
    onCardView: (Boolean) -> Unit = {},
    onCategoryOn: (Boolean) -> Unit = {},
    onAddAutoSide: (Boolean) -> Unit = {},
    onAddLockLeft: (Boolean) -> Unit = {},
    onVanish: (Boolean) -> Unit = {},
    categories: List<CategoryDef> = Categories.DEFAULT,
    onOpenCategories: () -> Unit = {},
    onCategoriesSynced: () -> Unit = {},
    onReminderChanged: () -> Unit = {}
) {
    // ★2026-12-11 外观设置：主题三档 + 震动开关（底层早就有，设置页之前没入口）
    var themeMode by remember { mutableStateOf(ThemePrefs.load(ctx)) }
    var hapticOn by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_HAPTIC, true)) }
    var vanishOn by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_VANISH, true)) }
    var addAutoSide by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_ADD_AUTO_SIDE, true)) }
    var addLockLeft by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_ADD_LOCK_LEFT, false)) }
    // 视图设置：卡片视图 + 分类功能（两个独立开关）
    var cardViewOn by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_CARD_VIEW, false)) }
    var categoryOn by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_CATEGORY_ON, true)) }
    // ★2026-12-11 通知权限状态：打开设置页读一次；点了「开启通知」回来再读一次。
    //   回调 onNotifyPermission 之前从没被任何按钮调用 —— 用户根本没有入口，这是核心 bug。
    var notifState by remember {
        mutableStateOf(ReminderScheduler.permissionStatus(ctx))
    }
    var batteryIgnored by remember {
        mutableStateOf(ReminderScheduler.isIgnoringBatteryOptimizations(ctx))
    }
    var cfg by remember { mutableStateOf(TodoSync.load(ctx)) }
    var busy by remember { mutableStateOf(false) }
    // ★2026-12-10 同步状态栏（对齐桌面版 syncStatusText）：手机端原来只有一闪而过的
    //   Toast，用户根本不知道到底同步没同步。这里常驻显示「上次同步 HH:MM」/「未配置」/失败。
    var syncStatus by remember { mutableStateOf("") }
    var syncFailed by remember { mutableStateOf(false) }
    // 打开设置页 / 配置变化时读一次本地 meta 时间戳
    LaunchedEffect(cfg.url, cfg.user) {
        val ready = cfg.configured && cfg.pass.isNotBlank()
        if (!ready) {
            syncStatus = if (cfg.configured) "已配置（改动自动上传）" else "未配置"
            syncFailed = false
        } else {
            val ts = withContext(Dispatchers.IO) { TodoStore.readMeta(ctx) }
            syncStatus = if (ts > 0L) {
                val d = java.util.Date(ts)
                val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                "上次同步 ${fmt.format(d)}"
            } else "已配置（改动自动上传）"
        }
    }
    // ★云同步折叠：默认收起，弹窗一下矮一大截；其余分区同款点标题展开/收起
    var syncExpanded by remember { mutableStateOf(false) }
    var expAppearance by remember { mutableStateOf(false) }
    var expWidget by remember { mutableStateOf(false) }
    var expView by remember { mutableStateOf(false) }
    var expRemind by remember { mutableStateOf(false) }
    var expData by remember { mutableStateOf(false) }
    var expAbout by remember { mutableStateOf(false) }
    // 提醒选项状态放在顶层：选项弹窗必须挂在 dialogScope 之外，
    // 否则 Popup 锚点落在设置页滚动 Column 内，会整体下移并超出屏幕
    var leadMinutes by remember { mutableIntStateOf(Prefs.getInt(ctx, Prefs.KEY_REMIND_LEAD, 0)) }
    var morningOn by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_MORNING_REPORT, true)) }
    var morningTime by remember { mutableStateOf(Prefs.getString(ctx, Prefs.KEY_MORNING_TIME, "08:00")) }
    var showLeadPicker by remember { mutableStateOf(false) }
    var showMorningPicker by remember { mutableStateOf(false) }
    // ★桌面小部件设置：全部用本地 State 驱动，弹窗点选后文字/徽章立刻更新（不会「应用了但框没移」）
    var widgetStyle by remember {
        mutableStateOf(Prefs.getString(ctx, Prefs.KEY_WIDGET_STYLE, "classic").let {
            if (it == "card") "card" else "classic"
        })
    }
    var widgetCategory by remember { mutableStateOf(Prefs.getString(ctx, Prefs.KEY_WIDGET_CATEGORY, "")) }
    var widgetAlpha by remember { mutableIntStateOf(Prefs.getInt(ctx, Prefs.KEY_WIDGET_ALPHA, 100)) }
    var widgetPendingLines by remember {
        mutableIntStateOf(Prefs.getInt(ctx, Prefs.KEY_WIDGET_PENDING_LINES, 5))
    }
    var widgetDoneLines by remember { mutableIntStateOf(Prefs.getInt(ctx, Prefs.KEY_WIDGET_DONE_LINES, 5)) }
    var widgetShowDue by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_WIDGET_SHOW_DUE, true)) }
    var widgetShowPriority by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_WIDGET_SHOW_PRIORITY, true)) }
    var widgetShowProgress by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_WIDGET_SHOW_PROGRESS, true)) }
    var showWidgetStylePicker by remember { mutableStateOf(false) }
    var showWidgetCategoryPicker by remember { mutableStateOf(false) }
    var showWidgetAlphaPicker by remember { mutableStateOf(false) }
    var showWidgetPendingLinesPicker by remember { mutableStateOf(false) }
    var showWidgetDoneLinesPicker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    dialogScope(onDismiss) {
        // ★设置页云同步展开后会很长：限高 64% 屏高，避免弹窗底边压到底栏。
        //   GlassOverlay 的卡片上限 82% 居中后下沿会碰到 62dp 底栏，这里从内容侧收紧。
        val maxH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
        Column(
            Modifier
                .heightIn(max = maxH * 0.64f)
                .verticalScroll(rememberScrollState())
        ) {
            DialogTitle("设置")
            Spacer(Modifier.height(10.dp))
            // ★分组卡片式设置：云同步 / 外观 / 视图 / 提醒 / 数据 / 关于
            // 与其余分区一致：点标题行直接展开/收起，去掉内层冗余的「配置」行
            SettingSection("云同步", TodoIcon.ALL, trailing = syncStatus,
                expanded = syncExpanded, onToggle = { syncExpanded = !syncExpanded }) {
            Spacer(Modifier.height(10.dp))
            Text("服务器地址", color = InkSecondary, fontSize = Type.TINY)
            Spacer(Modifier.height(2.dp))
            GlassTextField(
                value = cfg.url, onValueChange = { cfg = cfg.copy(url = it) },
                placeholder = "https://dav.jianguoyun.com/dav"
            )
            Spacer(Modifier.height(8.dp))
            GlassTextField(value = cfg.user, onValueChange = { cfg = cfg.copy(user = it) }, placeholder = "账号（邮箱）")
            Spacer(Modifier.height(8.dp))
            GlassTextField(
                value = cfg.pass, onValueChange = { cfg = cfg.copy(pass = it) },
                placeholder = "应用密码（不是登录密码）", password = true
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "密码用 Android Keystore 加密保存。云端文件 xixi-todo/todos.json 与 categories.json，与电脑版同名。",
                color = InkMuted, fontSize = Type.TINY
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) {
                    GlassButton("保存配置", primary = true, onClick = {
                        if (busy) return@GlassButton
                        busy = true
                        scope.launch {
                            withContext(Dispatchers.IO) { TodoSync.save(ctx, cfg) }
                            // ★2026-12-10 对齐桌面版 autoSyncPull：保存配置后自动拉一次，
                            //   走「谁新用谁」(force=0)，绝不因为刚填配置就覆盖本地新数据。
                            //   与 App 启动同步同一套判定：本地新→不覆盖；云端新→备份后覆盖；相等→跳过。
                            if (cfg.ready) {
                                syncStatus = "正在连接云端…"
                                withContext(Dispatchers.IO) { TodoSync.syncCategoriesOnce(ctx) }
                                withContext(Dispatchers.Main) { onCategoriesSynced() }
                                val r = withContext(Dispatchers.IO) { TodoSync.download(ctx) }
                                val pull = r.first
                                if (pull == null) {
                                    syncFailed = true
                                    syncStatus = "云端无数据：${r.second}"
                                } else {
                                    val list = withContext(Dispatchers.IO) { TodoStore.parse(pull.content) }
                                    if (list == null) {
                                        syncFailed = true
                                        syncStatus = "云端格式不对，未同步"
                                    } else {
                                        val localTs = withContext(Dispatchers.IO) { TodoStore.readMeta(ctx) }
                                        val localFile = java.io.File(ctx.filesDir, TodoStore.FILE_NAME)
                                        val localHasData = localFile.exists() && localFile.length() > 2
                                        val remoteTs = pull.updatedAt
                                        // ★2026-12-10 与桌面 autoSyncPull→sync_pull(force=0) 完全对齐：
                                        //   云端无 meta(ts=0) 或本地无数据 → 用云端；ts 相等 → 跳过；
                                        //   本地有数据且 ts 更新 → 判本地新，**反推上云**（不是只提示）。
                                        val cloudWins = remoteTs <= 0L || !localHasData || remoteTs > localTs
                                        val same = remoteTs > 0L && remoteTs == localTs && localHasData
                                        when {
                                            same -> {
                                                syncFailed = false
                                                syncStatus = "已是最新（${list.size} 条）"
                                            }
                                            !cloudWins -> {
                                                // 本地新 → 不覆盖本地，把本地数据推上云（桌面 sync_pull 同款）
                                                val pushed = withContext(Dispatchers.IO) {
                                                    val local = TodoStore.load(ctx)
                                                    val now = System.currentTimeMillis()
                                                    val r = TodoSync.upload(ctx, TodoStore.serialize(local), now)
                                                    if (r.first) {
                                                        TodoSync.markSynced(ctx, now)
                                                    }
                                                    Pair(r.first, r.second)
                                                }
                                                withContext(Dispatchers.Main) {
                                                    onSynced(
                                                        withContext(Dispatchers.IO) { TodoStore.load(ctx) },
                                                        withContext(Dispatchers.IO) { TodoStore.readMeta(ctx) }
                                                    )
                                                }
                                                syncFailed = !pushed.first
                                                syncStatus = if (pushed.first) "本地更新，已推到云端"
                                                             else "反推失败：${pushed.second}"
                                            }
                                            else -> {
                                                val result = withContext(Dispatchers.IO) {
                                                    val backup = TodoStore.backupBeforeOverwrite(ctx)
                                                    val saved = TodoStore.save(ctx, list)
                                                    val ts = if (remoteTs > 0L) remoteTs else System.currentTimeMillis()
                                                    if (saved) {
                                                        TodoSync.markSynced(ctx, ts)
                                                    }
                                                    Triple(list, ts, backup.isNotBlank())
                                                }
                                                withContext(Dispatchers.Main) {
                                                    onSynced(result.first, result.second)
                                                }
                                                syncFailed = false
                                                val d = java.util.Date(result.second)
                                                val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                                                syncStatus = "已自动同步 ${result.first.size} 条 · ${fmt.format(d)}" +
                                                    (if (result.third) "（已备份）" else "")
                                            }
                                        }
                                    }
                                }
                            }
                            AppToast.show("配置已保存")
                            busy = false
                        }
                    })
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    GlassButton("测试连接", enabled = !busy, onClick = {
                        if (busy) return@GlassButton
                        busy = true
                        scope.launch {
                            // ★先落盘表单配置：原来按钮读的是旧配置，改了地址/密码测的还是旧的
                            withContext(Dispatchers.IO) { TodoSync.save(ctx, cfg) }
                            syncStatus = "正在连接…"
                            val r = withContext(Dispatchers.IO) { TodoSync.test(ctx) }
                            syncFailed = !r.first
                            syncStatus = if (r.first) "连接正常" else "连接失败：${r.second}"
                            AppToast.show(if (r.first) "连接正常" else "失败：${r.second}")
                            busy = false
                        }
                    })
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) {
                    GlassButton("上传到云端", enabled = !busy, onClick = {
                        if (busy) return@GlassButton
                        busy = true
                        scope.launch {
                            syncStatus = "正在上传…"
                            val now = System.currentTimeMillis()
                            val r = withContext(Dispatchers.IO) {
                                TodoSync.save(ctx, cfg)
                                val content = TodoStore.serialize(TodoStore.load(ctx))
                                val main = TodoSync.upload(ctx, content, now)
                                val cats = TodoSync.forceUploadCategories(ctx)
                                if (main.first && !cats.first)
                                    false to "待办已传，分类上传失败：${cats.second}"
                                else main
                            }
                            // 上传成功才写本地 meta（对齐桌面 _do_push）
                            if (r.first) withContext(Dispatchers.IO) {
                                TodoSync.markSynced(ctx, now)
                            }
                            withContext(Dispatchers.Main) { onCategoriesSynced() }
                            syncFailed = !r.first
                            syncStatus = if (r.first) {
                                val d = java.util.Date(now)
                                val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                                "已上传 · ${fmt.format(d)}"
                            } else "上传失败：${r.second}"
                            AppToast.show(if (r.first) "已上传" else "失败：${r.second}")
                            busy = false
                        }
                    })
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    GlassButton("从云端下载", enabled = !busy, onClick = {
                        if (busy) return@GlassButton
                        busy = true
                        scope.launch {
                            syncStatus = "正在下载…"
                            withContext(Dispatchers.IO) { TodoSync.save(ctx, cfg) }
                            val r = withContext(Dispatchers.IO) { TodoSync.download(ctx) }
                            val pull = r.first
                            if (pull == null) {
                                syncFailed = true
                                syncStatus = "下载失败：${r.second}"
                                AppToast.show("失败：${r.second}")
                                busy = false
                                return@launch
                            }
                            val list = withContext(Dispatchers.IO) { TodoStore.parse(pull.content) }
                            if (list == null) {
                                syncFailed = true
                                syncStatus = "云端格式不对，未同步"
                                AppToast.show("云端格式不对")
                                busy = false
                                return@launch
                            }
                            val catRes = withContext(Dispatchers.IO) { TodoSync.forceDownloadCategories(ctx) }
                            withContext(Dispatchers.Main) { onCategoriesSynced() }
                            // ★手动点「从云端下载」= 强制云端覆盖本地，不做时间戳反推，
                            //   与桌面版 sync_pull('1') 语义一致。时间戳判定只用于自动同步。
                            val result = withContext(Dispatchers.IO) {
                                val backup = TodoStore.backupBeforeOverwrite(ctx)
                                val saved = TodoStore.save(ctx, list)
                                val ts = if (pull.updatedAt > 0L) pull.updatedAt else System.currentTimeMillis()
                                if (saved) {
                                    TodoSync.markSynced(ctx, ts)
                                }
                                Triple(list, ts,
                                    if (!saved) "写入本地失败"
                                    else "已从云端同步 ${list.size} 条" +
                                        (if (backup.isNotBlank()) "（已备份）" else ""))
                            }
                            syncFailed = result.second <= 0L || !catRes.first
                            syncStatus = result.third + (if (catRes.first) "" else "（分类下载失败：${catRes.second}）")
                            AppToast.show(result.third)
                            onSynced(result.first, result.second)  // 刷新内存，不用重启
                            busy = false
                        }
                    })
                }
            }
            } // SettingSection 云同步
            Spacer(Modifier.height(6.dp))
            SettingSection("外观", TodoIcon.SUN, expanded = expAppearance,
                onToggle = { expAppearance = !expAppearance }) {
                Text("主题", color = InkSecondary, fontSize = Type.TINY,
                    modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                Spacer(Modifier.height(4.dp))
                GlassSegmented(
                    options = listOf("跟随系统", "浅色", "深色"),
                    selectedIndex = listOf("system", "light", "dark").indexOf(themeMode)
                        .coerceAtLeast(0),
                    onSelect = { idx ->
                        val mode = listOf("system", "light", "dark")[idx]
                        themeMode = mode
                        onThemeMode(mode)
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)
                )
                SettingSwitch("自动变化位置", "跟随拇指触摸习惯换到顺手一侧",
                    addAutoSide, TodoIcon.ALL) {
                    val currentLeft = if (addAutoSide)
                        Prefs.getString(ctx, Prefs.KEY_ADD_SIDE_AUTO, "right") == "left"
                    else addLockLeft
                    addAutoSide = !addAutoSide
                    Prefs.setBool(ctx, Prefs.KEY_ADD_AUTO_SIDE, addAutoSide)
                    // 关自动时锁住当前所在侧，避免突然跳回默认右侧
                    if (!addAutoSide) {
                        addLockLeft = currentLeft
                        Prefs.setBool(ctx, Prefs.KEY_ADD_LOCK_LEFT, currentLeft)
                        onAddLockLeft(currentLeft)   // 同步主界面锁侧状态，避免添加钮跳回右侧
                    }
                    onAddAutoSide(addAutoSide)
                    AppToast.show(if (addAutoSide) "添加钮已跟随握持习惯" else "已锁定在当前一侧")
                }
                SettingSwitch("锁定在左侧", "关闭自动时生效：开=左侧，关=右侧",
                    addLockLeft, TodoIcon.PIN) {
                    addLockLeft = !addLockLeft
                    Prefs.setBool(ctx, Prefs.KEY_ADD_LOCK_LEFT, addLockLeft)
                    if (addAutoSide) {
                        addAutoSide = false
                        Prefs.setBool(ctx, Prefs.KEY_ADD_AUTO_SIDE, false)
                        onAddAutoSide(false)
                    }
                    onAddLockLeft(addLockLeft)
                    AppToast.show(if (addLockLeft) "添加按钮已锁定在左侧" else "添加按钮已锁定在右侧")
                }
                SettingSwitch("震动反馈", "点击与长按的轻震提示", hapticOn, TodoIcon.CHECK) {
                    hapticOn = !hapticOn
                    Prefs.setBool(ctx, Prefs.KEY_HAPTIC, hapticOn)
                    AppToast.show(if (hapticOn) "震动已开启" else "震动已关闭")
                }
                SettingSwitch("粒子消散动画", "删除与完成事项时的光感粒子飘散",
                    vanishOn, TodoIcon.ALL) {
                    vanishOn = !vanishOn
                    Prefs.setBool(ctx, Prefs.KEY_VANISH, vanishOn)
                    onVanish(vanishOn)
                    AppToast.show(if (vanishOn) "粒子消散已开启" else "粒子消散已关闭")
                }
            }

            SettingSection("桌面小部件", TodoIcon.ALL, expanded = expWidget,
                onToggle = { expWidget = !expWidget }) {
                SettingAction("样式",
                    "点开选择经典清单或卡片玻璃",
                    TodoIcon.TODAY,
                    badge = if (widgetStyle == "card") "卡片玻璃" else "经典清单",
                    onClick = { showWidgetStylePicker = true })
                SettingAction("展示分类",
                    "只显示所选分类的待办，默认全部",
                    TodoIcon.PIN,
                    badge = if (widgetCategory.isBlank()) "全部" else widgetCategory,
                    onClick = { showWidgetCategoryPicker = true })
                SettingAction("背景透明度",
                    "只调背景深浅，文字始终清晰",
                    TodoIcon.SUN,
                    badge = "$widgetAlpha%",
                    onClick = { showWidgetAlphaPicker = true })
                SettingAction("未完成显示条数",
                    "上方显示未完成与分项，最多 10 条；总数过多会被桌面裁切",
                    TodoIcon.ALL,
                    badge = "$widgetPendingLines 条",
                    onClick = { showWidgetPendingLinesPicker = true })
                SettingAction("已完成显示条数",
                    "进度下方显示最近已完成项，最多 10 条",
                    TodoIcon.DONE,
                    badge = if (widgetDoneLines == 0) "不显示" else "$widgetDoneLines 条",
                    onClick = { showWidgetDoneLinesPicker = true })
                SettingSwitch("显示截止时间", "逾期 / 今天 / 明天 / 具体日期",
                    widgetShowDue, TodoIcon.OVERDUE) {
                    widgetShowDue = !widgetShowDue
                    Prefs.setBool(ctx, Prefs.KEY_WIDGET_SHOW_DUE, widgetShowDue)
                    WidgetUpdater.refreshAll(ctx)
                }
                SettingSwitch("显示重要度", "行尾显示高 / 中 / 低色点",
                    widgetShowPriority, TodoIcon.CHECK) {
                    widgetShowPriority = !widgetShowPriority
                    Prefs.setBool(ctx, Prefs.KEY_WIDGET_SHOW_PRIORITY, widgetShowPriority)
                    WidgetUpdater.refreshAll(ctx)
                }
                SettingSwitch("显示完成进度", "底部进度条与已完成数",
                    widgetShowProgress, TodoIcon.ALL) {
                    widgetShowProgress = !widgetShowProgress
                    Prefs.setBool(ctx, Prefs.KEY_WIDGET_SHOW_PROGRESS, widgetShowProgress)
                    WidgetUpdater.refreshAll(ctx)
                }
            }

            SettingSection("视图", TodoIcon.ALL, expanded = expView,
                onToggle = { expView = !expView }) {
                SettingSwitch("卡片视图", "开启后切换为卡片式首页与日历视图",
                    cardViewOn, TodoIcon.TODAY) {
                    cardViewOn = !cardViewOn
                    Prefs.setBool(ctx, Prefs.KEY_CARD_VIEW, cardViewOn)
                    onCardView(cardViewOn)
                    AppToast.show(if (cardViewOn) "已切换卡片视图" else "已恢复原界面")
                }
                SettingSwitch("分类功能", "待办可归入分类，双端同步不丢字段",
                    categoryOn, TodoIcon.PIN) {
                    categoryOn = !categoryOn
                    Prefs.setBool(ctx, Prefs.KEY_CATEGORY_ON, categoryOn)
                    onCategoryOn(categoryOn)
                    AppToast.show(if (categoryOn) "分类已开启" else "分类已关闭")
                }
                SettingAction(
                    "分类管理",
                    "添加、编辑或删除分类，共 ${categories.size} 类",
                    TodoIcon.EDIT,
                    badge = "${categories.size} 类",
                    onClick = onOpenCategories
                )
            }

            SettingSection("提醒", TodoIcon.OVERDUE, expanded = expRemind,
                onToggle = { expRemind = !expRemind }) {
                SettingAction(
                    "通知权限",
                    if (notifState.first) notifState.second else "到点弹横幅通知，避免漏提醒",
                    TodoIcon.OVERDUE,
                    badge = if (notifState.first) "已开启" else "需设置",
                    badgeTint = if (notifState.first) Palette.success else com.xixi.todo.nativeapp.ui.theme.DangerRed
                ) {
                    onNotifyPermission()
                    notifState = ReminderScheduler.permissionStatus(ctx)
                }
                if (!notifState.first && ReminderScheduler.isKnownChineseRom()) {
                    Text("小米/vivo 等机型还需打开「悬浮通知 / 横幅提醒」",
                        color = InkMuted, fontSize = Type.TINY,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp))
                }
                SettingAction(
                    "自启动 / 电池优化",
                    if (batteryIgnored) "已加入白名单，提醒不会被冻结"
                    else "未加入白名单，国产 ROM 可能冻结到点提醒",
                    TodoIcon.SETTINGS,
                    badge = if (batteryIgnored) "已设置" else "待处理",
                    badgeTint = if (batteryIgnored) Palette.success else com.xixi.todo.nativeapp.ui.theme.DangerRed
                ) {
                    onBatteryWhitelist()
                    batteryIgnored = ReminderScheduler.isIgnoringBatteryOptimizations(ctx)
                }
                SettingSwitch("每日晨报", "每天提醒当天有几项任务要完成",
                    morningOn, TodoIcon.OVERDUE) {
                    morningOn = !morningOn
                    Prefs.setBool(ctx, Prefs.KEY_MORNING_REPORT, morningOn)
                    onReminderChanged()
                }
                SettingAction("晨报时间", "当前 $morningTime 推送晨报", TodoIcon.TODAY,
                    badge = morningTime) { showMorningPicker = true }
                SettingAction("提前提醒",
                    if (leadMinutes == 0) "到点提醒" else "提前 $leadMinutes 分钟提醒",
                    TodoIcon.OVERDUE,
                    badge = if (leadMinutes == 0) "0 分" else "$leadMinutes 分") {
                    showLeadPicker = true
                }
                SettingAction("测试提醒", "5 秒后弹一条测试通知，确认横幅可用",
                    TodoIcon.CHECK) {
                    try {
                        val am = ctx.getSystemService(android.app.AlarmManager::class.java)
                        val pi = android.app.PendingIntent.getBroadcast(
                            ctx, 99997,
                            android.content.Intent(ctx, ReminderReceiver::class.java)
                                .apply { action = ReminderScheduler.ACTION_TEST },
                            android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                                android.app.PendingIntent.FLAG_IMMUTABLE
                        )
                        am?.setExact(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
                            android.os.SystemClock.elapsedRealtime() + 5000, pi)
                        AppToast.show("5 秒后弹测试通知")
                    } catch (t: Throwable) { AppToast.show("测试提醒失败") }
                }
            }

            SettingSection("数据", TodoIcon.DONE, expanded = expData,
                onToggle = { expData = !expData }) {
                SettingAction("导出备份", "保存全部待办为 JSON 文件", TodoIcon.ALL, onClick = onExportBackup)
                SettingAction("导入恢复", "从备份文件恢复（覆盖前自动备份）", TodoIcon.EDIT, onClick = onImportBackup)
                SettingAction("清除已完成", "移除所有已完成的待办", TodoIcon.DELETE,
                    badgeTint = com.xixi.todo.nativeapp.ui.theme.DangerRed, onClick = onClearDone)
            }

            SettingSection("关于", TodoIcon.SETTINGS,
                trailing = "v" + com.xixi.todo.nativeapp.BuildConfig.VERSION_NAME,
                expanded = expAbout, onToggle = { expAbout = !expAbout }) {
                SettingAction("检测更新", "检查是否有新版本", TodoIcon.OVERDUE, onClick = onCheckUpdate)
                SettingAction("更新日志", "查看各版本改动", TodoIcon.ALL, onClick = onChangelog)
            }
            Spacer(Modifier.height(10.dp))
            GlassButton("完成", primary = true, onClick = onDismiss)
            Spacer(Modifier.height(12.dp))
        }
    }

    // ★选项弹窗挂在 dialogScope 之外：Popup 锚点才是根窗口，居中显示不偏移
    if (showLeadPicker) {
        val leadOptions = listOf(0, 5, 15, 30, 60)
        GlassOptionPicker(
            title = "提前提醒",
            options = leadOptions.map { if (it == 0) "到点提醒" else "提前 $it 分钟" },
            selectedIndex = leadOptions.indexOf(leadMinutes).coerceAtLeast(0),
            onDismiss = { showLeadPicker = false },
            onSelect = { idx ->
                leadMinutes = leadOptions[idx]
                Prefs.setInt(ctx, Prefs.KEY_REMIND_LEAD, leadMinutes)
                onReminderChanged()
            }
        )
    }
    if (showMorningPicker) {
        val morningOptions = listOf("07:00", "07:30", "08:00", "08:30", "09:00")
        GlassOptionPicker(
            title = "每日晨报时间",
            options = morningOptions,
            selectedIndex = morningOptions.indexOf(morningTime).coerceAtLeast(0),
            onDismiss = { showMorningPicker = false },
            onSelect = { idx ->
                morningTime = morningOptions[idx]
                Prefs.setString(ctx, Prefs.KEY_MORNING_TIME, morningTime)
                onReminderChanged()
            }
        )
    }
    if (showWidgetStylePicker) {
        val styleValues = listOf("classic", "card")
        GlassOptionPicker(
            title = "桌面小部件样式",
            options = listOf("经典清单", "卡片玻璃"),
            selectedIndex = styleValues.indexOf(widgetStyle).coerceAtLeast(0),
            onDismiss = { showWidgetStylePicker = false },
            onSelect = { idx ->
                widgetStyle = styleValues[idx]
                Prefs.setString(ctx, Prefs.KEY_WIDGET_STYLE, widgetStyle)
                WidgetUpdater.refreshAll(ctx)
                AppToast.show("小部件样式：${if (widgetStyle == "card") "卡片玻璃" else "经典清单"}")
            }
        )
    }
    if (showWidgetAlphaPicker) {
        val alphaOptions = listOf(20, 40, 60, 80, 100)
        GlassOptionPicker(
            title = "小部件背景透明度",
            options = alphaOptions.map { "$it%" },
            selectedIndex = alphaOptions.indexOf(widgetAlpha).coerceAtLeast(0),
            onDismiss = { showWidgetAlphaPicker = false },
            onSelect = { idx ->
                widgetAlpha = alphaOptions[idx]
                Prefs.setInt(ctx, Prefs.KEY_WIDGET_ALPHA, widgetAlpha)
                WidgetUpdater.refreshAll(ctx)
            }
        )
    }
    if (showWidgetPendingLinesPicker) {
        val pendingOptions = listOf(3, 5, 10)
        GlassOptionPicker(
            title = "未完成显示条数",
            options = pendingOptions.map { "$it 条" },
            selectedIndex = pendingOptions.indexOf(widgetPendingLines).coerceAtLeast(0),
            onDismiss = { showWidgetPendingLinesPicker = false },
            onSelect = { idx ->
                widgetPendingLines = pendingOptions[idx]
                Prefs.setInt(ctx, Prefs.KEY_WIDGET_PENDING_LINES, widgetPendingLines)
                WidgetUpdater.refreshAll(ctx)
            }
        )
    }
    if (showWidgetDoneLinesPicker) {
        val doneOptions = listOf(0, 5, 10)
        GlassOptionPicker(
            title = "已完成显示条数",
            options = doneOptions.map { if (it == 0) "不显示" else "$it 条" },
            selectedIndex = doneOptions.indexOf(widgetDoneLines).coerceAtLeast(0),
            onDismiss = { showWidgetDoneLinesPicker = false },
            onSelect = { idx ->
                widgetDoneLines = doneOptions[idx]
                Prefs.setInt(ctx, Prefs.KEY_WIDGET_DONE_LINES, widgetDoneLines)
                WidgetUpdater.refreshAll(ctx)
            }
        )
    }
    if (showWidgetCategoryPicker) {
        GlassOverlay(onDismiss = { showWidgetCategoryPicker = false }, maxWidthFraction = 0.9f) {
            Column {
                DialogTitle("小部件展示分类")
                Spacer(Modifier.height(10.dp))
                CategoryChips(
                    selected = if (widgetCategory.isBlank()) "全部" else widgetCategory,
                    categories = listOf(CategoryDef("全部", "#4F46E5")) + categories
                ) { label ->
                    val next = if (label == "全部") "" else label
                    widgetCategory = next
                    Prefs.setString(ctx, Prefs.KEY_WIDGET_CATEGORY, next)
                    WidgetUpdater.refreshAll(ctx)
                    AppToast.show("小部件分类：${if (next.isBlank()) "全部" else next}")
                    showWidgetCategoryPicker = false
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun segButtons(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    // 凹槽 + 凸起玻璃的选中态（同 GlassSegmented）：一眼看出选了哪项，不靠紫色下划线。
    // 6 个中文按钮平分一行会折行，故每行最多 3 个。
    val isDark = com.xixi.todo.nativeapp.ui.theme.LocalIsDark.current
    val rows = labels.chunked(3)
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFEFF2F9))
                    .border(
                        1.dp,
                        if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFE3E9F4),
                        androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    )
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                row.forEachIndexed { j, label ->
                    val i = labels.indexOf(label)
                    val on = i == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .then(
                                if (on) Modifier.glassStatic(
                                    corner = 9, veil = 0f, flat = true,
                                    pressed = false
                                ) else Modifier
                            )
                            .safeClickable { onSelect(i) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label, fontSize = 13.sp,
                            color = if (on) com.xixi.todo.nativeapp.ui.theme.AccentIndigo else InkSecondary,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * 分类单行横滑胶囊（替代原 3 行 segButtons，弹窗高度直降 ~86dp）。
 * 色点与卡片视图 CATEGORY_STYLES 同序，选中态用原 App 靛蓝玻璃。
 */
@Composable
private fun CategoryChips(
    selected: String,
    categories: List<CategoryDef>,
    onSelect: (String) -> Unit
) {
    val isDark = com.xixi.todo.nativeapp.ui.theme.LocalIsDark.current
    Row(
        Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .background(if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFEFF2F9))
            .border(1.dp,
                if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFE3E9F4),
                androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        categories.forEach { cat ->
            val label = cat.name
            val dotColor = Categories.parseColor(cat.colorHex)
            val on = label == selected
            Box(
                Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                    .then(if (on) Modifier.glassStatic(corner = 9, veil = 0f, flat = true) else Modifier)
                    .safeClickable { onSelect(label) }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                    Spacer(Modifier.width(5.dp))
                    Text(label, color = if (on) AccentIndigo else InkSecondary,
                        fontSize = Type.TINY,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
    }
}

/**
 * 首次打开引导弹窗：一句话就能设日期/时间/重复，只弹一次（是否弹过由 TodoApp 用
 * SharedPreferences 记住）。原来那张常驻在列表里的「快速添加」卡已删除。
 */
@Composable
fun FirstRunGuideDialog(onDismiss: () -> Unit) {
    dialogScope(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            DialogTitle("快速上手")
            Spacer(Modifier.height(8.dp))
            DialogMessage("添加待办时，直接在内容里写日期、时间和重复，保存后会自动识别，不用单独填表。")
            Spacer(Modifier.height(14.dp))
            val samples = listOf(
                "明天 交报告" to "设成明天的截止日期",
                "明天9点 开会" to "日期 + 提醒时间一起设",
                "周会 每周" to "设成每周重复"
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                samples.forEach { (sample, desc) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                            .background(if (com.xixi.todo.nativeapp.ui.theme.LocalIsDark.current)
                                Color.White.copy(alpha = 0.06f) else Color(0xFFF1F4FB))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(sample, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        Text(desc, color = InkMuted, fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            GlassButton("知道了", primary = true, onClick = onDismiss)
        }
    }
}

/** 顶栏标题改名弹窗：点标题触发，空标题驳回，保存回传新标题。 */
@Composable
fun RenameTitleDialog(
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(current) }
    dialogScope(onDismiss) {
        Column {
            DialogTitle("修改标题")
            Spacer(Modifier.height(14.dp))
            FieldLabel("应用名称")
            GlassTextField(value = text, onValueChange = { text = it },
                placeholder = "给待办清单起个名字", singleLine = true)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) { GlassButton("取消", onClick = onDismiss) }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    GlassButton("保存", primary = true, onClick = {
                        val t = text.trim()
                        if (t.isBlank()) { AppToast.show("标题不能为空"); return@GlassButton }
                        onSave(t)
                    })
                }
            }
        }
    }
}

/** 更新提示弹窗：只展示版本号 + 更新日志，主按钮跳浏览器下载 APK。 */
@Composable
fun UpdateDialog(
    version: String,
    notes: String,
    percent: Int = -1,          // -1=未开始下载
    status: String = "",        // 测速/下载/失败提示
    onDismiss: () -> Unit,
    onSkip: () -> Unit,
    onUpdate: () -> Unit,
    onInstall: () -> Unit = {},
    onBrowser: () -> Unit = {}
) {
    dialogScope(onDismiss) {
        Column {
            // ★照徒步小记：标题带 NewReleases 图标，副标题固定文案
            DialogTitle("新版本 v$version", icon = Icons.Filled.Info)
            Spacer(Modifier.height(6.dp))
            Text("下载完成后按系统提示安装",
                color = InkMuted, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(10.dp))
            // notes 是纯文本（【新增】/【修复】/【优化】），按行显示，可滚动
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState())
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                    .background(if (com.xixi.todo.nativeapp.ui.theme.LocalIsDark.current)
                        Color.White.copy(alpha = 0.06f) else Color(0xFFF1F4FB))
                    .padding(12.dp)
            ) {
                notes.lines().filter { it.isNotBlank() }.take(60).forEach { line ->
                    val isHeader = line.startsWith("【") && line.endsWith("】")
                    Text(line,
                        color = if (isHeader) com.xixi.todo.nativeapp.ui.theme.AccentIndigo else Ink,
                        fontSize = if (isHeader) 13.sp else 12.sp,
                        fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                        lineHeight = 18.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            // 应用内更新：自动选最快镜像 + 断点续传 + 进度条 + 安装，一个按钮搞定
            if (percent >= 0) {
                Text(status.ifBlank { "正在下载… $percent%" },
                    color = InkSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                // ★照徒步小记：自绘 6dp 进度条，圆角 3dp
                Box(Modifier.fillMaxWidth().height(6.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                    .background(InkMuted.copy(alpha = 0.08f))) {
                    Box(Modifier.fillMaxWidth(percent.coerceIn(0, 100) / 100f).height(6.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                        .background(com.xixi.todo.nativeapp.ui.theme.AccentIndigo))
                }
                if (percent >= 100) {
                    Spacer(Modifier.height(10.dp))
                    GlassButton("安装更新", primary = true, onClick = onInstall)
                }
            } else {
                if (status.isNotBlank() && (status.contains("失败") || status.contains("错误"))) {
                    Text(status, color = com.xixi.todo.nativeapp.ui.theme.DangerRed, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("改用浏览器下载",
                        color = com.xixi.todo.nativeapp.ui.theme.AccentIndigo,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.safeClickable(onClick = onBrowser))
                    Spacer(Modifier.height(6.dp))
                } else if (status.isNotBlank()) {
                    Text(status, color = InkSecondary, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                }
                GlassButton("立即更新", primary = true, onClick = onUpdate)
            }
            Spacer(Modifier.height(10.dp))
            // ★照徒步小记：只留「稍后再说」一个次要按钮（去掉"跳过此版"）
            GlassButton("稍后再说", onClick = onDismiss)
        }
    }
}

/**
 * 待办详情弹窗：只显示信息 + 一个关闭按钮，不提供编辑。
 * 点列表卡片任意非操作区打开。
 */
@Composable
fun TodoDetailDialog(
    todo: Todo,
    onClose: () -> Unit,
    onEdit: ((Todo) -> Unit)? = null,
    onDelete: ((Todo) -> Unit)? = null,
    subtasks: List<Todo> = emptyList(),
    onToggleSubtask: ((Todo) -> Unit)? = null,
    onAddSubtask: (() -> Unit)? = null
) {
    val repeatText = when (todo.repeat) {
        "daily" -> "每天"; "weekday" -> "工作日"; "weekly" -> "每周"
        "monthly" -> "每月"; "yearly" -> "每年"; else -> "不重复"
    }
    val prioText = when (todo.priority) {
        "high" -> "高"; "low" -> "低"; else -> "中"
    }
    dialogScope(onClose) {
        Column {
            DialogTitle("待办详情")
            Spacer(Modifier.height(14.dp))
            val rows = listOfNotNull(
                "内容" to todo.title,
                "状态" to if (todo.done) "已完成" else "未完成",
                "优先级" to prioText,
                todo.due.takeIf { it.isNotBlank() }?.let { "截止日期" to it },
                todo.time.takeIf { it.isNotBlank() }?.let { "提醒时间" to it },
                "重复" to repeatText,
                todo.note.takeIf { it.isNotBlank() }?.let { "备注" to it },
                if (todo.pinned) "置顶" to "是" else null
            )
            rows.forEachIndexed { i, (label, value) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                        .background(if (com.xixi.todo.nativeapp.ui.theme.LocalIsDark.current)
                            Color.White.copy(alpha = 0.06f) else Color(0xFFF1F4FB))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(label, color = InkMuted, fontSize = 12.sp, modifier = Modifier.width(64.dp))
                    Text(value, color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
                if (i != rows.lastIndex) Spacer(Modifier.height(6.dp))
            }
            if (todo.parentId.isBlank()) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("分项", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (subtasks.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Text("${subtasks.count { it.done }}/${subtasks.size}",
                            color = AccentIndigo, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.weight(1f))
                    if (onAddSubtask != null) {
                        Box(
                            Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.BUTTON.dp))
                                .background(AccentIndigo.copy(alpha = 0.12f))
                                .safeClickable(onClickLabel = "添加分项", onClick = onAddSubtask)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) { Text("添加分项", color = AccentIndigo, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                if (subtasks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    subtasks.forEach { k ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RoundCheckBox(k.done) { onToggleSubtask?.invoke(k) }
                            Spacer(Modifier.width(9.dp))
                            Text(
                                k.title,
                                color = if (k.done) InkMuted else Ink,
                                fontSize = 13.sp,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            // ★窄卡片隐藏行内三钮，编辑/删除入口补在详情弹窗里
            if (onEdit != null || onDelete != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    onEdit?.let { cb ->
                        Box(Modifier.weight(1f)) { GlassButton("编辑", onClick = { cb(todo) }) }
                    }
                    onDelete?.let { cb ->
                        Box(Modifier.weight(1f)) { GlassButton("删除", onClick = { cb(todo) }) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            GlassButton("关闭", primary = true, onClick = onClose)
        }
    }
}

/** 完整更新日志弹窗：从第一版起，按新增/修复/优化分组，可滚动。 */
@Composable
fun ChangelogDialog(onDismiss: () -> Unit) {
    // ★照徒步小记：默认只展开最新一版，历史折叠点开看
    var expanded by remember { mutableStateOf(setOf(0)) }
    dialogScope(onDismiss) {
        Column {
            DialogTitle("更新日志", icon = Icons.Filled.Info)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("xixiの待办 · 手机版", color = InkMuted, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Text("${Changelog.versions.size} 个版本", color = InkMuted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Changelog.versions.forEachIndexed { vi, v ->
                    val open = vi in expanded
                    val nItems = v.added.size + v.fixed.size + v.optimized.size
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .background(if (com.xixi.todo.nativeapp.ui.theme.LocalIsDark.current)
                                Color.White.copy(alpha = 0.06f) else Color(0xFFF1F4FB))
                            .safeClickable {
                                expanded = if (open) expanded - vi else expanded + vi
                            }
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(v.version, color = com.xixi.todo.nativeapp.ui.theme.AccentIndigo,
                                fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            if (vi == 0) {
                                Spacer(Modifier.width(6.dp))
                                Text("最新", color = com.xixi.todo.nativeapp.ui.theme.AccentIndigo,
                                    fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                                        .background(com.xixi.todo.nativeapp.ui.theme.AccentIndigo.copy(alpha = 0.12f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp))
                            }
                            Spacer(Modifier.weight(1f))
                            if (!open) Text("$nItems 项", color = InkMuted, fontSize = 10.sp)
                            Spacer(Modifier.width(4.dp))
                            Text(v.date, color = InkMuted, fontSize = 10.sp)
                        }
                        if (open) {
                            Spacer(Modifier.height(8.dp))
                            if (v.added.isNotEmpty()) {
                                Text("新增", color = com.xixi.todo.nativeapp.ui.theme.AccentIndigo,
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                v.added.forEach { Text("＋ $it", color = Ink, fontSize = 11.sp, lineHeight = 17.sp) }
                            }
                            if (v.fixed.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text("修复", color = com.xixi.todo.nativeapp.ui.theme.AccentIndigo,
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                v.fixed.forEach { Text("＋ $it", color = InkSecondary, fontSize = 11.sp, lineHeight = 17.sp) }
                            }
                            if (v.optimized.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text("优化", color = com.xixi.todo.nativeapp.ui.theme.AccentIndigo,
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                v.optimized.forEach { Text("＋ $it", color = InkSecondary, fontSize = 11.sp, lineHeight = 17.sp) }
                            }
                        }
                    }
                    if (vi != Changelog.versions.lastIndex) Spacer(Modifier.height(10.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            GlassButton("关闭", primary = true, onClick = onDismiss)
        }
    }
}

/**
 * 分类管理：新增 / 重命名 / 改色 / 删除（设置 → 视图 → 分类管理）。
 * 删除的分类下待办由 TodoApp 归入第一项「收集箱」，不丢数据。
 */
@Composable
fun CategoryManagerDialog(
    categories: List<CategoryDef>,
    onSave: (List<CategoryDef>, List<CategoryDef>) -> Unit,
    onDismiss: () -> Unit
) {
    var list by remember { mutableStateOf(categories) }
    var editingIndex by remember { mutableStateOf(-1) }   // -1=未编辑，>=0=编辑第几项，Int.MAX_VALUE=新增
    var draftName by remember { mutableStateOf("") }
    var draftColor by remember { mutableStateOf(Categories.COLOR_SWATCHES[0]) }
    var pendingDelete by remember { mutableStateOf<CategoryDef?>(null) }

    fun openAdd() {
        editingIndex = Int.MAX_VALUE
        draftName = ""
        draftColor = Categories.COLOR_SWATCHES[list.size % Categories.COLOR_SWATCHES.size]
        pendingDelete = null
    }
    fun openEdit(i: Int) {
        editingIndex = i
        draftName = list[i].name
        draftColor = list[i].colorHex
        pendingDelete = null
    }
    fun commitDraft() {
        val name = draftName.trim().take(12)
        if (name.isBlank()) { AppToast.show("分类名不能为空"); return }
        if (list.any { it.name == name && (editingIndex == Int.MAX_VALUE || list[editingIndex].name != name) }) {
            AppToast.show("已有同名分类")
            return
        }
        list = if (editingIndex == Int.MAX_VALUE) list + CategoryDef(name, draftColor)
               else list.toMutableList().also { it[editingIndex] = CategoryDef(name, draftColor) }
        editingIndex = -1
    }

    dialogScope(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            DialogTitle("分类管理")
            Spacer(Modifier.height(4.dp))
            Text("自定义分类名称与颜色，删除后该分类下的待办会归入「${list.firstOrNull()?.name ?: "收集箱"}」",
                color = InkMuted, fontSize = Type.TINY)
            Spacer(Modifier.height(10.dp))

            list.forEachIndexed { i, c ->
                val tint = Categories.parseColor(c.colorHex)
                Row(
                    Modifier.fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.INPUT.dp))
                        .flatCard(veil = 0.55f, dark = com.xixi.todo.nativeapp.ui.theme.LocalIsDark.current)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(tint))
                    Spacer(Modifier.width(8.dp))
                    Text(c.name, color = Ink, fontSize = Type.BODY, fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f), maxLines = 1)
                    Text("编辑", color = AccentIndigo, fontSize = Type.TINY,
                        modifier = Modifier.safeClickable { openEdit(i) }
                            .padding(horizontal = 6.dp, vertical = 4.dp))
                    Text("删除", color = com.xixi.todo.nativeapp.ui.theme.DangerRed, fontSize = Type.TINY,
                        modifier = Modifier.safeClickable {
                            if (list.size <= 1) { AppToast.show("至少保留一个分类"); return@safeClickable }
                            pendingDelete = c
                        }.padding(horizontal = 6.dp, vertical = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
            }

            if (editingIndex >= 0) {
                Spacer(Modifier.height(6.dp))
                Column(
                    Modifier.fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.INPUT.dp))
                        .glassStatic(corner = Radii.INPUT, veil = 0.30f, flat = true)
                        .padding(10.dp)
                ) {
                    Text(if (editingIndex == Int.MAX_VALUE) "新增分类" else "编辑分类",
                        color = Ink, fontSize = Type.CAPTION, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    GlassTextField(value = draftName, onValueChange = { draftName = it },
                        placeholder = "分类名称（最多 12 字）", singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    Text("颜色", color = InkSecondary, fontSize = Type.TINY)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Categories.COLOR_SWATCHES.forEach { hex ->
                            val on = draftColor.equals(hex, ignoreCase = true)
                            Box(
                                Modifier.size(24.dp).clip(CircleShape)
                                    .background(Categories.parseColor(hex))
                                    .then(if (on) Modifier.border(2.dp, Ink, CircleShape) else Modifier)
                                    .safeClickable { draftColor = hex }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { GlassButton("取消", onClick = { editingIndex = -1 }) }
                        Box(Modifier.weight(1f)) { GlassButton("保存", primary = true, onClick = { commitDraft() }) }
                    }
                }
            }

            if (pendingDelete != null) {
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier.fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(Radii.INPUT.dp))
                        .glassStatic(corner = Radii.INPUT, veil = 0.30f, flat = true)
                        .padding(10.dp)
                ) {
                    Text("删除「${pendingDelete!!.name}」？该分类下待办将归入「${list.first().name}」",
                        color = Ink, fontSize = Type.TINY)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { GlassButton("取消", onClick = { pendingDelete = null }) }
                        Box(Modifier.weight(1f)) {
                            GlassButton("删除", onClick = {
                                val target = pendingDelete ?: return@GlassButton
                                list = list.filter { it.name != target.name }
                                pendingDelete = null
                                AppToast.show("已删除「${target.name}」")
                            })
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            GlassButton("＋ 新增分类", onClick = { openAdd() })
            Spacer(Modifier.height(8.dp))
            GlassButton("完成", primary = true, onClick = {
                onSave(list, categories)
                onDismiss()
            })
            Spacer(Modifier.height(8.dp))
        }
    }
}
