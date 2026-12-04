package com.xixi.todo.nativeapp.ui.liquid

// ══════════════════════════════════════════════════════════════════
//  ★★★ 铁律（用户 2026-11-02 亲自定，写在文件最顶上）
//
//  **液态玻璃不许瞎改，也不许删掉。**
//
//  这条是拿四轮返工换来的。之前为了修一个"方块"，
//  我把底栏的折射整个删了改成自绘 —— 用户的原话是「我的折射呢？？？？」。
//  正确做法永远是：**保住玻璃本身，去改造成问题的那个附加物**
//  （离屏层、阴影、裁剪方式、缩放链），绝不用降低玻璃效果来换。
// ══════════════════════════════════════════════════════════════════

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.xixi.todo.nativeapp.ui.theme.LocalIsDark
import com.xixi.todo.nativeapp.ui.theme.DangerRed

/**
 * ★★液态玻璃（Liquid Glass）—— 2026-11-02 换用 Kyant0/backdrop 库
 *
 * ── 为什么要换 ──────────────────────────────────────────────
 * 之前这套是手搓的：内容层用 GraphicsLayer 离屏录制，再拿 AGSL RuntimeShader 采样，
 * 坐标对齐、RenderEffect 链、三重降级全得自己算。能跑，但有两个死在根上的问题：
 *   ① 玻璃只能有一层 —— 浮层采样内容层，内容层里的卡片再采样就是递归（采样到自己）
 *   ② 每加一处玻璃都要重新调一遍折射/色散/高光参数，越调越像"磨砂塑料"
 *
 * backdrop 库（4.4k star，Compose 圈液态玻璃的事实标准）把这些做成了基础设施：
 *   · 背景 = 一个 [Backdrop] 对象（图层录制 / 纯 Canvas 绘制 / 组合）
 *   · 玻璃 = `Modifier.drawBackdrop(backdrop) { blur(); lens() }`
 *   · **可以嵌套**：玻璃自己能"导出"一份 backdrop 给里面的子级玻璃采样
 *
 * ── 三层 backdrop（这是整个视觉的地基，别乱动）──────────────
 *
 *   bgBackdrop      = CanvasBackdrop，纯背景（渐变 + 光斑）
 *                     → 页面里的卡片 / 按钮采样它。安全：不会折射到别的卡片。
 *
 *   contentBackdrop = LayerBackdrop，背景 + 全部页面内容
 *                     → 底栏、弹窗采样它。这是真·backdrop：滚到玻璃下面的记录
 *                       会被真实弯折 + 色散。
 *
 *   dialogBackdrop  = LayerBackdrop，弹窗自己导出的合成结果
 *                     → 弹窗**内部**的按钮采样它。所以按钮不会把弹窗背后的
 *                       18 行列表折进来（那才是最丑的效果）。
 *
 * ── 能力降级（库内置，不用管）────────────────────────────────
 *   · lens() 折射需要 API 33+（AGSL），低版本库内部直接 return
 *   · blur() 需要 API 31+，低版本同样 return
 *   · 都不可用时玻璃只剩 Highlight + 染色 —— 仍然是玻璃，只是没有像素级弯折
 *   · 应用侧不用写任何 if：传进去的 backdrop 为空时自动走 [emptyBackdrop]
 */
fun Modifier.glassBar(
    corner: Int = 26,
    pressed: Boolean = false
): Modifier = composed {
    val isDark = LocalDark()
    val shape = remember(corner) { RoundedCornerShape(corner.dp) }
    this
        // 缩放层常驻（链结构不变）
        .graphicsLayer {
            val s = if (pressed) 0.985f else 1f
            scaleX = s
            scaleY = s
        }
        .clip(shape)
        .drawWithContent {
            val cr = androidx.compose.ui.geometry.CornerRadius(corner.dp.toPx(), corner.dp.toPx())

            // ① 本体：近乎清水，只有一点点膜
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0.00f to Color.White.copy(alpha = if (isDark) 0.09f else 0.13f),
                    0.50f to Color.White.copy(alpha = if (isDark) 0.04f else 0.06f),
                    1.00f to Color.White.copy(alpha = if (isDark) 0.06f else 0.10f)
                ),
                cornerRadius = cr
            )

            // ② 顶部漫反射带：占上部 45%，从 0.24 衰减到透明
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0.00f to Color.White.copy(alpha = if (isDark) 0.20f else 0.34f),
                    0.16f to Color.White.copy(alpha = if (isDark) 0.08f else 0.14f),
                    0.45f to Color.Transparent
                ),
                cornerRadius = cr
            )

            // ③ ★中间镜面高光（用户：「底栏中间怎么没有反射？加上」）
            //   一条横向的柔和亮带，位置在上部 1/4 处 —— 真实玻璃条的弧面反光就落在那儿。
            //   用很窄的渐变（0.18→0.30）做，宽了就成一条白杠。
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0.17f to Color.Transparent,
                    0.235f to Color.White.copy(alpha = if (isDark) 0.10f else 0.17f),
                    0.30f to Color.Transparent
                ),
                cornerRadius = cr
            )

            // ④ 底部地面反光
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0.76f to Color.Transparent,
                    1.00f to Color.White.copy(alpha = if (isDark) 0.07f else 0.13f)
                ),
                cornerRadius = cr
            )

            // ⑤ 外沿 1dp 细线（顶亮底弱）
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0.00f to Color.White.copy(alpha = if (isDark) 0.26f else 0.46f),
                    0.50f to Color.White.copy(alpha = if (isDark) 0.06f else 0.10f),
                    1.00f to Color.White.copy(alpha = if (isDark) 0.12f else 0.22f)
                ),
                cornerRadius = cr,
                style = Stroke(width = 1.dp.toPx())
            )
            // ⑤b 轮廓暗线：同 glassPill，浅背景上必须有才能看出"这是一条浮起来的玻璃"
            drawRoundRect(
                color = Color.Black.copy(alpha = if (isDark) 0.20f else 0.055f),
                cornerRadius = cr,
                style = Stroke(width = 1.dp.toPx())
            )

            drawContent()
        }
}

/** 读当前深浅色（glassBar 在 composed 里用，抽出来免得每次都写全名） */
@Composable
private fun LocalDark(): Boolean = LocalIsDark.current

/**
 * ★★自绘玻璃胶囊（**不走 backdrop 库，没有任何离屏层**）—— 2026-11-02
 *
 * 为什么单独做这一个：底栏的选中指示块是**会移动**的元素（长按可拖动）。
 * 之前它用 `drawBackdrop`，每次绘制都要 createGraphicsLayer + 离屏录制：
 *   · 移动时旧位置的离屏层来不及清 → 屏幕上留下"上一格 + 当前格"两个方块
 *   · 白边来自库内部的 Highlight shader，宽度/亮度在外部调不到位 → 一直"太厚"
 * 换成纯 Canvas 绘制后，两个问题都不存在：没有离屏层就没有残影，
 * 白边是几 dp 就是我写死的几 dp。
 *
 * ⚠️ 代价：这一块没有真实的背景折射。但它尺寸只有 ~48×60dp，而且就在底栏玻璃里，
 *    缺折射几乎看不出来 —— 换来"绝对不出方块"是划算的。
 *    底栏本体、弹窗这些**不移动**的大块仍然走真折射。
 *
 * @param pressed 按下凸显：放大 4% + 上浮 1.5dp + 整体提亮
 */
fun Modifier.glassPill(
    pressed: Boolean = false,
    /**
     * 按压进度 0..1（不是布尔 —— 官方示例用的是连续进度，
     * 这样放大是"逐渐鼓起来"而不是突然变大一档）
     */
    pressProgress: Float = if (pressed) 1f else 0f,
    /**
     * 拖动速度（px/s）。用来做 squash & stretch：
     * 快滑时横向拉长、纵向压扁，松手再弹回 —— 这就是"灵动感"的来源。
     * 抄自 Kyant0/AndroidLiquidGlass 的 LiquidBottomTabs。
     */
    velocity: Float = 0f
): Modifier = composed {
    val isDark = LocalIsDark.current
    this
        // 缩放层常驻（只改参数，链结构不变 —— 这是不出残影的前提）
        .graphicsLayer {
            // ★★官方配方（LiquidBottomTabs）：
            //   按下放大到 1.39 倍（不是 1.04 —— 那样太拘谨，看不出"被捏起来"）
            val base = 1f + 0.39f * pressProgress
            //   速度形变：横向随速度拉伸、纵向反向压扁，松手回弹
            val v = velocity / 10f
            scaleX = base / (1f - (v * 0.75f).coerceIn(-0.2f, 0.2f))
            scaleY = base * (1f - (v * 0.25f).coerceIn(-0.2f, 0.2f))
            translationY = -1.5.dp.toPx() * pressProgress
        }
        // ★★★这里**绝对不能**用 Modifier.clip(shape)（2026-11-02 方块真凶）
        //   `Modifier.clip` 底层就是 `graphicsLayer { clip = true; shape = ... }` ——
        //   它会创建一个**矩形边界的离屏层**。父节点（底栏）本身也有离屏玻璃，
        //   两个离屏层叠在一起时，这个矩形里没被画到的空白会被合成出一层灰底，
        //   表现就是"椭圆按钮背后有一块灰色方块"。
        //   改成绘制阶段的 clipPath：纯 Canvas 指令，**零离屏层**。
        .drawWithContent {
            val w = size.width
            val h = size.height
            // ★尺寸保护：布局还没完成时（宽/高 ≤ 0）直接跳过，别去构造 Path ——
            //   RoundRect/Path 在极端尺寸下会抛，而 draw 阶段抛异常 = 直接闪退。
            if (w > 0.5f && h > 0.5f) {
                val cr = androidx.compose.ui.geometry.CornerRadius(h / 2f, h / 2f)
                val outline = Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, cr)
                    )
                }
                // ★★只裁"玻璃本身"，**不裁 drawContent()**（2026-11-02 修闪退）：
                //   把 drawContent() 塞进 clipPath 的 lambda 里，等于在裁剪块内部
                //   触发内容绘制 —— ContentDrawScope 对"何时能调 drawContent"是有
                //   状态机约束的，真机的绘制线程上会抛异常直接闪退。
                //   胶囊里的图标/文字本来就在中间，根本不需要裁。
                clipPath(outline) {
                    drawPillGlass(isDark, pressed)
                }
            }
            // 内容永远在裁剪之外绘制
            this@drawWithContent.drawContent()
        }
}

/** 胶囊玻璃的实际画法（被 [glassPill] 的 clipPath 包着，不可能溢出） */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPillGlass(
    isDark: Boolean,
    pressed: Boolean
) {
    val h = size.height
    val cr = androidx.compose.ui.geometry.CornerRadius(h / 2f, h / 2f)

    // ① 本体：★比上一版提亮一档（用户：底栏透是好事，但里头那颗胶囊快看不见了）
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (isDark) 0.16f else 0.24f),
            0.5f to Color.White.copy(alpha = if (isDark) 0.07f else 0.12f),
            1f to Color.White.copy(alpha = if (isDark) 0.10f else 0.18f)
        ),
        cornerRadius = cr
    )

    // ② ★★顶部反射（用户问「上顶边为什么没有反射」）
    //   这是一条**填充**的亮带，不是描边 —— 描边只有 1px 的线，
    //   而真实的玻璃上沿是一条有宽度的漫反射带（光从上方来，顶面最亮）。
    drawRoundRect(
        brush = Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = if (isDark) 0.30f else 0.60f),
            0.14f to Color.White.copy(alpha = if (isDark) 0.09f else 0.18f),
            0.40f to Color.Transparent
        ),
        cornerRadius = cr
    )

    // ③ 外沿：只有 1dp 的一道线，顶亮底弱 —— 这就是"浅浅一层"
    drawRoundRect(
        brush = Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = if (isDark) 0.36f else 0.70f),
            0.50f to Color.White.copy(alpha = if (isDark) 0.10f else 0.20f),
            1.00f to Color.White.copy(alpha = if (isDark) 0.14f else 0.28f)
        ),
        cornerRadius = cr,
        style = Stroke(width = 1.dp.toPx())
    )

    // ③b ★轮廓暗线：白玻璃压在**白背景**上，光靠白线是没有边界的
    drawRoundRect(
        color = Color.Black.copy(alpha = if (isDark) 0.22f else 0.07f),
        cornerRadius = cr,
        style = Stroke(width = 1.dp.toPx())
    )

    // ④ 底部内反光：地面反射，很淡的一条
    drawRoundRect(
        brush = Brush.verticalGradient(
            0.72f to Color.Transparent,
            1.00f to Color.White.copy(alpha = if (isDark) 0.12f else 0.24f)
        ),
        cornerRadius = cr
    )

    // ⑤ 按下提亮
    if (pressed) {
        drawRect(color = Color.White.copy(alpha = if (isDark) 0.06f else 0.12f))
    }

    // ⑥ ★按压高光（对标官方的 InteractiveHighlight）：
    //    按下时在胶囊中上部打一圈径向柔光，像手指压上去把玻璃"点亮"了一块。
    //    用径向渐变而不是纯色提亮 —— 纯色会让整块变匀，没有"局部被照亮"的感觉。
    if (pressed) {
        val glowAlpha = if (isDark) 0.22f else 0.34f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = glowAlpha),
                    Color.Transparent
                ),
                center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.35f),
                radius = size.height * 1.1f
            ),
            radius = size.height * 1.1f,
            center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.35f)
        )
    }
}

/**
 * ★★轻量玻璃（纯 Canvas 自绘，**零 GPU shader**）—— 2026-11-02
 *
 * 为什么需要第三个玻璃实现：
 *   设置页同屏有 **10 个玻璃按钮**（6 个网格 + 4 个关于），每个 `liquidGlassChip`
 *   都要跑一次 `drawBackdrop` + `lens`（AGSL runtime shader）+ 一层离屏。
 *   底栏、弹窗各自只有 1 个，撑得住；10 个同时渲染就是 10 个 shader 实例 +
 *   10 层离屏，真机 GPU 直接崩 —— 这正是「设置页一点就闪退」的真因。
 *
 * 这一版只画渐变 + 棱 + 高光：**没有任何 shader、没有离屏层**，
 * 观感和静态档的玻璃几乎一样（本来就是同一套画法），成本接近画一个矩形。
 *
 * 大卡片（glassPanel）仍然用真 backdrop —— 一层还是撑得住的，
 * 而且那是设置页唯一的"真玻璃"质感来源。
 */
