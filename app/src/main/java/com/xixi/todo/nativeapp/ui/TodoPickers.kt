package com.xixi.todo.nativeapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xixi.todo.nativeapp.ui.theme.Ink
import com.xixi.todo.nativeapp.ui.theme.InkMuted
import com.xixi.todo.nativeapp.ui.theme.InkSecondary
import com.xixi.todo.nativeapp.ui.theme.Radii
import com.xixi.todo.nativeapp.ui.theme.LocalIsDark
import com.xixi.todo.nativeapp.ui.liquid.glassStatic
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 日期时间选择器 —— 1:1 搬徒步小记验证过的 GlassDateTimePicker。
 * 待办的截止日期与提醒时间本来就是两个字段：这里一次把两个都选了，
 * 确定后回传 (due="yyyy-MM-dd", time="HH:mm")，任一可为空。
 *
 * 为什么不做成裸文本框：手打 2026-13-45 这种脏日期会让排序/「今天」筛选全乱。
 */
@Composable
fun TodoDateTimePicker(
    initialDue: String,
    initialTime: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    val isDark = LocalIsDark.current
    val cal = remember(initialDue, initialTime) { parseDueTime(initialDue, initialTime) }

    var year by remember { mutableStateOf(cal.get(Calendar.YEAR)) }
    var month by remember { mutableStateOf(cal.get(Calendar.MONTH) + 1) }
    var day by remember { mutableStateOf(cal.get(Calendar.DAY_OF_MONTH)) }
    var hour by remember { mutableStateOf(cal.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableStateOf(cal.get(Calendar.MINUTE)) }

    val today = remember {
        Calendar.getInstance().let {
            Triple(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH))
        }
    }
    val daysInMonth = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year); set(Calendar.MONTH, month - 1); set(Calendar.DAY_OF_MONTH, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val lead = remember(year, month) {
        val c = Calendar.getInstance().apply {
            set(Calendar.YEAR, year); set(Calendar.MONTH, month - 1); set(Calendar.DAY_OF_MONTH, 1)
        }
        (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }
    LaunchedEffect(year, month, daysInMonth) {
        if (day > daysInMonth) day = daysInMonth
    }

    GlassOverlay(onDismiss = onDismiss, maxWidthFraction = 0.92f) {
        Column(Modifier.fillMaxWidth()) {
            DialogTitle("选择日期时间")
            Spacer(Modifier.height(14.dp))

            // 月份切换
            Row(verticalAlignment = Alignment.CenterVertically) {
                dtStepArrow(Icons.Outlined.ChevronLeft, "上个月") {
                    if (month == 1) { month = 12; year -= 1 } else month -= 1
                }
                Text(
                    "${year} 年 ${month} 月",
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
                dtStepArrow(Icons.Outlined.ChevronRight, "下个月") {
                    if (month == 12) { month = 1; year += 1 } else month += 1
                }
            }
            Spacer(Modifier.height(8.dp))

            // 星期
            Row(Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { w ->
                    Text(w, fontSize = 11.sp, color = InkMuted,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(4.dp))

            // 日期网格
            val rows = (lead + daysInMonth + 6) / 7
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0 until rows) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in 0 until 7) {
                            val d = r * 7 + c - lead + 1
                            if (d < 1 || d > daysInMonth) {
                                Spacer(Modifier.weight(1f).height(34.dp))
                            } else {
                                val sel = d == day
                                val isToday = year == today.first && month == today.second && d == today.third
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            when {
                                                sel -> com.xixi.todo.nativeapp.ui.theme.AccentIndigo
                                                isDark -> Color.White.copy(alpha = 0.08f)
                                                else -> Color(0xFF94A3B8).copy(alpha = 0.16f)
                                            }
                                        )
                                        .then(
                                            if (isToday && !sel) Modifier.border(
                                                1.dp,
                                                com.xixi.todo.nativeapp.ui.theme.AccentIndigo.copy(
                                                    alpha = if (isDark) 0.7f else 0.5f),
                                                RoundedCornerShape(999.dp)
                                            ) else Modifier
                                        )
                                        .safeClickable { day = d },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "$d", fontSize = 12.5.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        color = when {
                                            sel -> Color.White
                                            isDark -> Color(0xFFF3F4F6).copy(alpha = 0.8f)
                                            else -> Color(0xFF334155).copy(alpha = 0.85f)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    FieldLabel("时")
                    dtStepper(hour, onMinus = { hour = if (hour == 0) 23 else hour - 1 },
                        onPlus = { hour = if (hour == 23) 0 else hour + 1 })
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel("分")
                    // ★2026-12-11 用户要求 1 分钟进制（原来 5 分钟一跳），长按连发微调
                    dtStepper(minute,
                        onMinus = { minute = if (minute == 0) 59 else minute - 1 },
                        onPlus = { minute = if (minute == 59) 0 else minute + 1 })
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(Modifier.weight(1f)) {
                    GlassButton("清除", onClick = {
                        onConfirm("", "")   // 两个都清空
                    })
                }
                Box(Modifier.weight(1f)) {
                    GlassButton("确定", primary = true, onClick = {
                        val due = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
                        val time = String.format(Locale.US, "%02d:%02d", hour, minute)
                        onConfirm(due, time)
                    })
                }
            }
        }
    }
}

/**
 * ★2026-12-11 长按连发：按下立即走一步，按住不放 350ms 后开始连续走，越按越快。
 * 时/分的加减和月份箭头都用它 —— 调时间不用一下一下点了。
 * 震动只在按下那一下给，连发不震（否则嗡嗡响）。
 */
@Composable
private fun Modifier.dtRepeatClick(onStep: () -> Unit): Modifier {
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = rememberCoroutineScope()
    var repeatJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    return this.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            SafeTap.tap(view)
            SafeTap.run { onStep() }          // 按下立即一步 = 单击效果
            // ★连发放到 composable 的 scope 跑：awaitEachGesture 是 restricted scope，
            //   里面不能 launch/withTimeout。这里在主协程等松手，松手就取消连发。
            repeatJob = scope.launch {
                var waitMs = 350L              // 首次连发延迟，避免误触
                while (true) {   // 松手时 repeatJob?.cancel() 会抛 CancellationException 退出
                    kotlinx.coroutines.delay(waitMs)
                    SafeTap.run { onStep() }
                    waitMs = maxOf(45L, (waitMs * 0.75).toLong())  // 逐渐加速到 45ms
                }
            }
            waitForUpOrCancellation()         // 松手 → 结束本次手势
            repeatJob?.cancel()
            repeatJob = null
        }
    }
}

@Composable
private fun dtStepArrow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .glassStatic(corner = 15, flat = true, veil = 0.22f)
            .dtRepeatClick(onStep = onClick)   // ★长按连翻月份
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, tint = Ink, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun dtStepper(value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().glassStatic(corner = Radii.INPUT, flat = true, veil = 0.22f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f).dtRepeatClick(onStep = onMinus).padding(vertical = 8.dp),
            contentAlignment = Alignment.Center) {
            Text("−", fontSize = 16.sp, color = Ink)
        }
        Text(String.format(Locale.US, "%02d", value), fontSize = 16.sp,
            fontWeight = FontWeight.Bold, color = Ink)
        Box(Modifier.weight(1f).dtRepeatClick(onStep = onPlus).padding(vertical = 8.dp),
            contentAlignment = Alignment.Center) {
            Text("＋", fontSize = 15.sp, color = Ink)
        }
    }
}

/** 可点击的日期/时间字段：玻璃条 + 值/占位 + 右箭头，取代裸输入框 */
@Composable
fun PickerField(
    value: String,
    placeholder: String,
    emoji: String? = null,
    onClick: () -> Unit
) {
    val isDark = LocalIsDark.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassStatic(corner = Radii.INPUT, flat = true, veil = 0.22f)
            .safeClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (emoji != null && value.isNotBlank()) {
            Text(emoji, fontSize = 14.sp)
            Spacer(Modifier.size(6.dp))
        }
        Text(
            value.ifBlank { placeholder },
            fontSize = 13.5.sp,
            color = if (value.isBlank()) InkMuted else Ink,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.Outlined.ChevronRight, null,
            tint = if (isDark) Color.White.copy(alpha = 0.35f) else Color(0xFF0F172A).copy(alpha = 0.25f),
            modifier = Modifier.size(13.dp)
        )
    }
}

/** 解析 due("yyyy-MM-dd") + time("HH:mm")，失败退回现在 */
private fun parseDueTime(due: String, time: String): Calendar {
    val c = Calendar.getInstance()
    val d = due.trim().replace('/', '-')
    val t = time.trim()
    try {
        if (d.length == 10) {
            val f = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()); f.isLenient = false
            f.parse(d)?.let { c.time = it }
        }
    } catch (e: Exception) { /* 用现在 */ }
    try {
        if (t.length >= 4) {
            val parts = t.split(":")
            c.set(Calendar.HOUR_OF_DAY, parts[0].toInt())
            c.set(Calendar.MINUTE, parts[1].take(2).toInt())
        }
    } catch (e: Exception) { /* 用现在 */ }
    return c
}

/**
 * 重复选项单选弹窗：取代原来 6 个按钮分两排的 segButtons。
 * 一行一个选项，点选即回传，不啰嗦。
 */
@Composable
fun RepeatPickerDialog(
    labels: List<String>,
    selectedIndex: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val isDark = LocalIsDark.current
    GlassOverlay(onDismiss = onDismiss, maxWidthFraction = 0.9f) {
        Column {
            DialogTitle("重复")
            Spacer(Modifier.height(10.dp))
            labels.forEachIndexed { i, label ->
                val on = i == selectedIndex
                Row(
                    Modifier
                        .fillMaxWidth()
                        .glassStatic(corner = Radii.INPUT, flat = true, veil = if (on) 0.3f else 0.12f)
                        .safeClickable {
                            onSelect(i)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, fontSize = 14.sp,
                        color = if (on) com.xixi.todo.nativeapp.ui.theme.AccentIndigo else Ink,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f))
                    if (on) {
                        TodoIcon(TodoIcon.CHECK, "已选",
                            tint = com.xixi.todo.nativeapp.ui.theme.AccentIndigo,
                            modifier = Modifier.size(18.dp))
                    }
                }
                if (i != labels.lastIndex) Spacer(Modifier.height(6.dp))
            }
        }
    }
}
