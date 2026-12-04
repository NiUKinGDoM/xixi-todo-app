package com.xixi.todo.nativeapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * 待办 App 专属图标 —— 全部 Canvas 手绘路径，不再用 Material 通用图标
 * （那套跟徒步小记撞脸）。统一 1.8 描边、圆头圆角，24 网格。
 */
// Lucide 官方 24x24 图标 path（ISC 许可，github.com/lucide-icons/lucide）
// 太阳：Lucide 原版是「1 圆 + 8 条独立 path」，合并时必须全部用绝对坐标 M，
// 否则相对 m 会接着上一条终点算，射线位置全乱。圆用 drawCircle 单独画。
private const val LUCIDE_SUN_RAYS =
    "M12 2L12 4M12 20L12 22M4.93 4.93L6.34 6.34M17.66 17.66L19.07 19.07" +
    "M2 12L4 12M20 12L22 12M6.34 17.66L4.93 19.07M19.07 4.93L17.66 3.52"
private const val LUCIDE_MOON =
    "M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401"

enum class TodoIcon {
    ALL, TODAY, PENDING, OVERDUE, DONE, SETTINGS, SUN, MOON, ADD, PIN, EDIT, DELETE, CHECK
}

@Composable
fun TodoIcon(
    icon: TodoIcon,
    contentDescription: String? = null,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier.semantics(mergeDescendants = true) {
        if (contentDescription != null) this.contentDescription = contentDescription
    }) {
        val u = size.minDimension / 24f
        fun px(v: Float) = v * u
        val w = 1.8f * u
        val stroke = Stroke(width = w, cap = androidx.compose.ui.graphics.StrokeCap.Round,
            join = androidx.compose.ui.graphics.StrokeJoin.Round)
        val line = { pts: FloatArray ->
            val p = Path()
            p.moveTo(px(pts[0]), px(pts[1]))
            for (i in 2 until pts.size step 2) p.lineTo(px(pts[i]), px(pts[i + 1]))
            drawPath(p, tint, style = stroke)
        }

        when (icon) {
            // 全部：三行清单（左边勾 + 右边横线）
            TodoIcon.ALL -> {
                floatArrayOf(3.5f, 7f, 5f, 8.5f, 8f, 5.2f).let(line)
                floatArrayOf(11f, 7f, 20f, 7f).let(line)
                floatArrayOf(3.5f, 12.5f, 5f, 14f, 8f, 10.7f).let(line)
                floatArrayOf(11f, 12.5f, 20f, 12.5f).let(line)
                floatArrayOf(3.5f, 18f, 5f, 19.5f, 8f, 16.2f).let(line)
                floatArrayOf(11f, 18f, 20f, 18f).let(line)
            }
            // 未完成：空心圆圈 + 中间小点（待办还没勾）
            TodoIcon.PENDING -> {
                val c = androidx.compose.ui.geometry.Offset(px(12f), px(12f))
                drawCircle(tint, radius = px(8f), center = c, style = stroke)
                drawCircle(tint, radius = px(2.2f), center = c)
            }
            // 已逾期：时钟 + 感叹号（指针指到 6 点方向）
            TodoIcon.OVERDUE -> {
                drawCircle(tint, radius = px(8f),
                    center = androidx.compose.ui.geometry.Offset(px(12f), px(12f)), style = stroke)
                line(floatArrayOf(12f, 7.5f, 12f, 14f))
                drawCircle(tint, radius = px(1.1f),
                    center = androidx.compose.ui.geometry.Offset(px(12f), px(17f)))
            }
            // 今天：日历 + 顶挂钩 + 中间勾
            TodoIcon.TODAY -> {
                val p = Path().apply {
                    moveTo(px(4f), px(6.5f)); lineTo(px(20f), px(6.5f))
                    lineTo(px(20f), px(20f)); lineTo(px(4f), px(20f)); close()
                }
                drawPath(p, tint, style = stroke)
                line(floatArrayOf(4f, 10.5f, 20f, 10.5f))
                line(floatArrayOf(8f, 4f, 8f, 8.5f))
                line(floatArrayOf(16f, 4f, 16f, 8.5f))
                line(floatArrayOf(9f, 15.3f, 11f, 17.3f, 15f, 12.8f))
            }
            // 完成：圆环 + 勾
            TodoIcon.DONE -> {
                drawCircle(tint, px(8f), Offset(px(12f), px(12f)), style = stroke)
                line(floatArrayOf(7.8f, 12.2f, 10.6f, 15f, 16.2f, 8.8f))
            }
            // 设置：三档滑块（横线 + 圆点），专属不撞齿轮
            TodoIcon.SETTINGS -> {
                line(floatArrayOf(3.5f, 7f, 20.5f, 7f))
                line(floatArrayOf(3.5f, 12f, 20.5f, 12f))
                line(floatArrayOf(3.5f, 17f, 20.5f, 17f))
                drawCircle(tint, px(2.6f), Offset(px(8.5f), px(7f)))
                drawCircle(tint, px(2.6f), Offset(px(15f), px(12f)))
                drawCircle(tint, px(2.6f), Offset(px(10.5f), px(17f)))
            }
            // ★太阳/月亮统一用 Lucide 官方图标（github.com/lucide-icons/lucide，ISC 许可）。
            //   PathParser 解析官方 24x24 网格坐标，再用 DrawScope.scale 整体缩放。
            //   ⚠️ 上一版用 Matrix.values[4] 当 scaleY 是错的（Compose Matrix 列主序，
            //      scaleY 在 [5]），导致 Y 没缩放、图形飞出方框。改用 DrawScope.scale：
            //      路径 + 描边一起缩放，不用担心矩阵下标，也不会变形。
            TodoIcon.SUN, TodoIcon.MOON -> {
                val data = if (icon == TodoIcon.SUN) LUCIDE_SUN_RAYS else LUCIDE_MOON
                val official = androidx.compose.ui.graphics.vector.PathParser()
                    .parsePathString(data).toPath()
                // 网格单位描边（1.8），scale(u) 后正好等于 1.8f*u 像素
                val gridStroke = Stroke(
                    width = 1.8f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round
                )
                // ★★pivot 必须是 Offset.Zero！DrawScope.scale 默认 pivot=Center（画布中心），
                //   而官方 path 坐标是 0..24 网格、原点在左上角。以画布中心为轴缩放 u 倍
                //   会把图形推出边界（这就是"飞出方框"的真正原因，SVG 验证没发现因为
                //   SVG 的 transform=scale 默认以原点为中心，和 Compose 不一样）。
                scale(scale = u, pivot = Offset.Zero) {
                    if (icon == TodoIcon.SUN) {
                        // Lucide sun 的中心圆：cx=12 cy=12 r=4（网格单位）
                        drawCircle(tint, radius = 4f,
                            center = Offset(12f, 12f), style = gridStroke)
                    }
                    drawPath(official, tint, style = gridStroke)
                }
            }
            // 添加：圆角十字
            TodoIcon.ADD -> {
                line(floatArrayOf(12f, 4.5f, 12f, 19.5f))
                line(floatArrayOf(4.5f, 12f, 19.5f, 12f))
            }
            // 置顶：图钉（三角头 + 针）
            TodoIcon.PIN -> {
                val p = Path().apply {
                    moveTo(px(8.5f), px(5f)); lineTo(px(15.5f), px(5f))
                    lineTo(px(14f), px(10f)); lineTo(px(16f), px(12.5f))
                    lineTo(px(8f), px(12.5f)); lineTo(px(10f), px(10f)); close()
                }
                drawPath(p, tint, style = stroke)
                line(floatArrayOf(12f, 12.5f, 12f, 20f))
            }
            // 编辑：铅笔
            TodoIcon.EDIT -> {
                val p = Path().apply {
                    moveTo(px(4f), px(20f)); lineTo(px(4.5f), px(16f))
                    lineTo(px(15f), px(5.5f)); lineTo(px(18.5f), px(9f))
                    lineTo(px(8f), px(19.5f)); close()
                }
                drawPath(p, tint, style = stroke)
                line(floatArrayOf(13f, 7.5f, 16.5f, 11f))
            }
            // 删除：垃圾桶
            TodoIcon.DELETE -> {
                line(floatArrayOf(4f, 7f, 20f, 7f))
                line(floatArrayOf(9.5f, 7f, 9.5f, 4.5f, 14.5f, 4.5f, 14.5f, 7f))
                val p = Path().apply {
                    moveTo(px(6f), px(7f)); lineTo(px(7f), px(20f))
                    lineTo(px(17f), px(20f)); lineTo(px(18f), px(7f))
                }
                drawPath(p, tint, style = stroke)
                line(floatArrayOf(10f, 10.5f, 10f, 16.5f))
                line(floatArrayOf(14f, 10.5f, 14f, 16.5f))
            }
            // 勾：单选确认
            TodoIcon.CHECK -> {
                line(floatArrayOf(5f, 12.5f, 10f, 17.5f, 19f, 7f))
            }
        }
    }
}
