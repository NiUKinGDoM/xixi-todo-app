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
fun Modifier.liquidGlassChip(
    corner: Int = com.xixi.todo.nativeapp.ui.theme.Radii.BUTTON,
    tint: Color? = null,
    strong: Boolean = false,
    pressed: Boolean = false,
    enabled: Boolean = true,
    flat: Boolean = false,
    pill: Boolean = false,
    /** 危险操作：极淡红底 + 0.9 红边（对齐 Web 版 .check-go-btn） */
    danger: Boolean = false,
    /** 危险 + 实心红 + 白字（Web .confirm-btn-delete，用于最终确认） */
    solidDanger: Boolean = false,
    /** 正向操作：淡绿底 + 绿边（对齐 Web 版计划详情「完成了 ✓」） */
    positive: Boolean = false
): Modifier = composed {

    // ══════════════════════════════════════════════════════════════
    //  ★★★全站按钮平面化（2026-11-02 用户：「所有的按钮也换为平面，
    //     所有设计语言统一为平面」）
    //
    //  原来的玻璃按钮是 backdrop 采样 + 折射 + 多层光影；现在整站统一成
    //  **一张实的圆角面 + 一条细边**，按下时只做轻微缩放和亮度变化。
    //
    //  ★底栏那颗胶囊不走这里（它是 glassPill），所以底栏的液态玻璃不受影响。
    //  ★原有参数全部保留（调用点一行都不用改），只是内部不再走 GPU 玻璃。
    // ══════════════════════════════════════════════════════════════
    // ★★★2026-11-03 全部改成 Web 量级（原来 0.30/0.55 配上旧的 base 0.86，出来是白板）
    //   Web `.glass-btn` = rgba(255,255,255,0.10)，hover 0.16，按下略提亮。
    val flatVeil = when {
        !enabled -> 0.06f
        pressed -> 0.20f
        strong -> 0.16f
        else -> 0.10f
    }
    return@composed this.glassStatic(
        corner = if (pill) 999 else corner,
        pressed = pressed,
        veil = flatVeil,
        flat = true,
        danger = danger,
        solidDanger = solidDanger,
        positive = positive
    )
    val isDark = LocalIsDark.current

    // 同 surface：本机没有 GPU 效果链就直接画静态玻璃，别碰 RuntimeShader
    if (!LiquidGlass.gpuEffectsUsable) {
        return@composed this.chipStaticGlass(corner, isDark, tint, strong, pressed, enabled, flat, pill)
    }

    val bd = LiquidGlass.resolve(LocalLiquidBackdrop.current)
    val shape: Shape = remember(corner, pill) {
        if (pill) RoundedCornerShape(percent = 50) else RoundedCornerShape(corner.dp)
    }
    val shapeProvider = remember(shape) { { shape } }

    val effects: BackdropEffectScope.() -> Unit = remember(strong) {
        {
            // 按钮矮：折射高度压到 4~6dp，再多就成鱼眼了
            if (LiquidGlass.lensUsable()) {
                try {
                    val h = (if (strong) 6f else 5f).dp.toPx()
                    lens(
                        refractionHeight = h,
                        // 同 surface：把"弯多狠"提上去，按钮边缘才有玻璃珠的效果
                        refractionAmount = h * 2.4f,
                        chromaticAberration = true
                    )
                } catch (t: Throwable) {
                    LiquidGlass.markLensBroken()
                }
            }
            // ★模糊压得很轻：按钮/胶囊是小面积，糊重了会变成一团雾贴在上面，
            //   反而看不出是玻璃（用户原话「现在还是太模糊了」）
            try {
                blur(radius = (if (strong) 4f else 3f).dp.toPx())
            } catch (t: Throwable) {
            }
        }
    }

    val highlightProvider = remember(strong, pressed) {
        // 按下时高光拉满：玻璃「凸显」的一半靠这个（另一半是 scale + 提亮）
        if (strong || pressed) strongHighlightProvider else DefaultHighlightProvider
    }
    val shadowProvider: () -> Shadow? = remember(strong, flat, isDark) {
        val s: Shadow? = when {
            flat -> null
            strong -> Shadow(
                radius = 6.dp,
                color = Color.Black.copy(alpha = if (isDark) 0.30f else 0.14f)
            )
            else -> Shadow(
                radius = 3.dp,
                color = Color.Black.copy(alpha = if (isDark) 0.24f else 0.08f)
            )
        }
        // ★永远返回一个 provider（flat 时它内部返回 null）。
        //   不能整个返回 null：remember 的 T 是非空的，返回 null 会让类型推断成 Nothing?
        { s }
    }

    this
        // ★★★方块的真正根因（2026-11-02 用户第三次反馈，这次治了根）：
        //   按下缩放原来是通过 drawBackdrop 的 `layerBlock` 传的 —— 那个参数为 null 时
        //   根本不挂 graphicsLayer，于是 Modifier 链在「按下多一层 / 松手少一层」之间来回变。
        //   链一变，节点就要重建渲染层，旧位置那块**矩形离屏层**没被及时清掉 ⇒
        //   屏幕上留下"当前按钮 + 上一个按钮"两个方块。
        //   修法：这一层 graphicsLayer **常驻**（永远在链上），按下时只改它的 scale 参数。
        //   链结构从此恒定，不再重建 → 方块消失。
        .graphicsLayer {
            val s = if (pressed) 1.06f else 1f
            scaleX = s
            scaleY = s
            translationY = if (pressed) -2.dp.toPx() else 0f
        }
        // ★同 surface：库不按 shape 裁，onDrawSurface 的 drawRect 是画满矩形的。
        //   不裁就露方角（切换时尤其明显）。
        .clip(shape)
        .drawBackdrop(
        backdrop = bd,
        shape = shapeProvider,
        effects = effects,
        highlight = highlightProvider,
        shadow = shadowProvider,
        // ★内壁阴影关掉（2026-11-02 修方块）：
        //   InnerShadow 走的是「独立 GraphicsLayer + 自绘 outline」，又多加一层离屏。
        //   "第二层玻璃"的厚度感改由 onDrawSurface 里内缩那一圈棱自己画 ——
        //   那一笔在 shape 裁剪之内，绝对不会露方角。
        innerShadow = null,
        // ★缩放已经挪到上面那层常驻 graphicsLayer 了，这里不再传 layerBlock
        //   （传了就又会出现"链长度变化"的问题）。
        layerBlock = null,
        onDrawSurface = {
            // ★本体要"薄"：玻璃的厚度靠边缘折射 + 棱 + 内壁，不靠一块白。
            //   用户连着两轮说"还不够透明"，所以这里一路压到 0.10 —— 几乎是清水。
            val a = when {
                pressed -> 0.18f   // 凸显：稍微亮一点就够了，亮太多就成白片
                strong -> 0.10f
                else -> 0.08f
            } * (if (enabled) 1f else 0.55f)
            // 本体：上亮下暗 = 有厚度
            drawRect(
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to (if (isDark) Color(0xFF3A4A66) else Color.White).copy(alpha = a + 0.06f),
                    0.5f to (if (isDark) Color(0xFF3A4A66) else Color.White).copy(alpha = a),
                    1f to (if (isDark) Color(0xFF223047) else Color(0xFFDDE6F5)).copy(alpha = a + 0.04f)
                )
            )
            // 强调色浸润（选中态不传 tint = 纯中性玻璃色）
            if (tint != null) {
                val ta = (if (strong) 0.14f else 0.08f) *
                    (if (pressed) 1.35f else 1f) *
                    (if (enabled) 1f else 0.5f)
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to tint.copy(alpha = ta * 0.5f),
                        1f to tint.copy(alpha = ta)
                    )
                )
            }

            // ★★轮廓暗线（2026-11-02）：白玻璃压在**白色弹窗**上会整块隐身 ——
            //   只剩一圈极淡的白边，看起来像"没有按钮"（本地备份弹窗里的
            //   「现在备份一份」就是这个毛病）。
            //   加一道 1dp 的淡暗轮廓把形状"扣"出来，白描边才像高光。
            val outlineR = androidx.compose.ui.geometry.CornerRadius(
                if (pill) size.height / 2f else corner.dp.toPx(),
                if (pill) size.height / 2f else corner.dp.toPx()
            )
            drawRoundRect(
                color = Color.Black.copy(
                    // 深色主题下 0.24 会把轮廓压成一条亮白线（暗底上的暗线反而显眼），收到 0.16
                    alpha = (if (isDark) 0.16f else 0.09f) * (if (enabled) 1f else 0.5f)
                ),
                cornerRadius = outlineR,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
            )

            // ══ 第二层玻璃 ═══════════════════════════════════════
            //   内缩 2dp 再画一个小一圈的胶囊棱（亮） + 更里面一道极淡的反光。
            //   这两笔就是"玻璃叠玻璃"的观感来源：看得到里面还有一层轮廓。
            val h = size.height
            val inset = (2f * density).coerceAtMost(h * 0.16f)
            if (inset > 0f && size.width > inset * 2.5f) {
                val w = size.width - inset * 2f
                val ih = h - inset * 2f
                // 内层形状跟外层一致：胶囊 or 圆角
                val ir = if (pill) ih / 2f else (corner.dp.toPx() - inset).coerceAtLeast(0f)
                val irc = androidx.compose.ui.geometry.CornerRadius(ir, ir)
                val tl = androidx.compose.ui.geometry.Offset(inset, inset)
                val isz = androidx.compose.ui.geometry.Size(w, ih)
                // ① 内层棱：上沿更亮，下沿保持一点（玻璃有朝向）
                //    ★亮度收到 0.34：原来 0.62 会和外面两道反光叠成三圈白边
                drawRoundRect(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (isDark) 0.14f else 0.34f),
                        0.45f to Color.White.copy(alpha = if (isDark) 0.04f else 0.09f),
                        1f to Color.White.copy(alpha = if (isDark) 0.06f else 0.15f)
                    ),
                    topLeft = tl,
                    size = isz,
                    cornerRadius = irc,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8f * density)
                )
                // ② 内层膜的极淡反光：越往里越透明，做出"厚度"
                drawRoundRect(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (isDark) 0.05f else 0.14f),
                        0.5f to Color.Transparent
                    ),
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = androidx.compose.ui.geometry.Size(w, ih * 0.55f),
                    cornerRadius = irc
                )
            }

            // ══ 外沿的内壁反光（2026-11-02「反射再多一点」）══════════
            //   按钮小，所以只做一圈 2.5dp 的渐变描边：顶部最亮、底部留一点地面反射。
            //   这一笔 + 库的 Highlight（贴最外沿）叠起来，边缘才有"厚玻璃棱"的双层反光。
            val or = androidx.compose.ui.geometry.CornerRadius(
                if (pill) size.height / 2f else corner.dp.toPx(),
                if (pill) size.height / 2f else corner.dp.toPx()
            )
            drawRoundRect(
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    0.00f to Color.White.copy(alpha = if (isDark) 0.14f else 0.26f),
                    0.35f to Color.White.copy(alpha = if (isDark) 0.03f else 0.06f),
                    1.00f to Color.White.copy(alpha = if (isDark) 0.08f else 0.14f)
                ),
                cornerRadius = or,
                // ★1.5dp：小按钮上再厚就成白圈了
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f * density)
            )
        }
    )
}

private val strongHighlightProvider: () -> Highlight? = {
    // 主操作略强一档，但同样收薄（1.6dp/0.88 那版白圈太显眼）
    Highlight(
        width = 1.0.dp,
        alpha = 1f,
        style = com.kyant.backdrop.highlight.HighlightStyle.Default(
            // ★backdrop 2.0.2：intensity 参数改成用 color 的 alpha 表达，亮度语义不变
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.66f),
            angle = 45f,
            falloff = 0.9f
        )
    )
}

/** 按钮的静态兜底：棱宽按控件高度缩放（40dp 的按钮用 6dp 的棱会糊死） */
private fun Modifier.chipStaticGlass(
    corner: Int,
    dark: Boolean,
    tint: Color?,
    strong: Boolean,
    pressed: Boolean,
    enabled: Boolean,
    flat: Boolean,
    pill: Boolean
): Modifier {
    val shape = if (pill) RoundedCornerShape(percent = 50) else RoundedCornerShape(corner.dp)
    val base = this
        // 凸显：和 GPU 档同一套手动（放大 + 上浮），缩放必须在 clip 之前
        .then(
            if (pressed) Modifier.graphicsLayer {
                scaleX = 1.06f; scaleY = 1.06f; translationY = -2.dp.toPx()
            } else Modifier
        )
        .then(
            if (flat) Modifier else Modifier.shadow(
                elevation = if (strong) 6.dp else 3.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (dark) 0.30f else 0.05f),
                spotColor = (tint ?: Color.Black).copy(alpha = if (dark) 0.30f else 0.14f)
            )
        )
        .clip(shape)
    return base.drawWithContent {
        val h = size.height
        // 棱宽按高度缩放：40dp 高的按钮棱约 1.2/2.4/4dp
        val u = (h * 0.030f).coerceIn(0.8f, 2.2f) * density
        val a0 = when {
            pressed -> 0.20f
            strong -> 0.12f
            else -> 0.10f
        } * (if (enabled) 1f else 0.6f)
        val topCol = if (dark) Color(0xFF3A4A66) else Color.White
        val botCol = if (dark) Color(0xFF223047) else Color(0xFFDDE6F5)
        // 胶囊时圆角按高度一半算，否则描边会超出实际轮廓
        val rPx = if (pill) h / 2f else corner.dp.toPx()
        val r = androidx.compose.ui.geometry.CornerRadius(rPx, rPx)

        // 本体：上亮下暗 = 有厚度
        drawRoundRect(
            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to topCol.copy(alpha = (a0 + 0.20f).coerceAtMost(0.92f)),
                0.45f to topCol.copy(alpha = a0 + 0.04f),
                1f to botCol.copy(alpha = (a0 + 0.14f).coerceAtMost(0.92f))
            ),
            cornerRadius = r
        )
        // 染色
        if (tint != null) {
            val ta = (if (strong) 0.42f else 0.13f) * (if (enabled) 1f else 0.5f)
            drawRoundRect(
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to tint.copy(alpha = ta * 0.55f),
                    1f to tint.copy(alpha = ta)
                ),
                cornerRadius = r
            )
        }
        // 厚壁 + 内侧暗边（★静态档同样收薄：0.92 的白圈在浅背景上像贴了胶带）
        drawRoundRect(
            color = Color.White.copy(alpha = (if (dark) 0.30f else 0.52f) * (if (enabled) 1f else 0.5f)),
            cornerRadius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = u)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = (if (dark) 0.08f else 0.18f) * (if (enabled) 1f else 0.4f)),
            cornerRadius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = u * 2.4f)
        )
        drawRoundRect(
            color = if (dark) Color.Black.copy(alpha = 0.26f) else Color(0xFF2B4A6B).copy(alpha = 0.10f),
            cornerRadius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = u * 4.2f)
        )
        // 定形线：白玻璃压白底，没有这条会像一团雾
        drawRoundRect(
            color = if (dark) Color.White.copy(alpha = 0.16f)
            else Color(0xFF8A97B8).copy(alpha = if (strong) 0.26f else 0.20f),
            cornerRadius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f * density)
        )
        // 顶部高光（★0.96 → 0.58：原来顶部一道纯白，配上厚壁就是"包了一圈白边"）
        drawRoundRect(
            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (dark) 0.30f else 0.58f),
                0.10f to Color.White.copy(alpha = if (dark) 0.09f else 0.20f),
                0.34f to Color.Transparent
            ),
            cornerRadius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = u * 1.1f)
        )

        // ══ 第二层玻璃（和 GPU 档同一套手法）══════════════════
        //   内缩 2dp 再画一个小一圈的胶囊棱。低版本真机只有这一档，
        //   少了这两笔就只是"一块半透明"，不是"玻璃叠玻璃"。
        val inset = (2f * density).coerceAtMost(h * 0.16f)
        if (inset > 0f && size.width > inset * 2.5f) {
            val iw = size.width - inset * 2f
            val ih = h - inset * 2f
            val irPx = if (pill) ih / 2f else (rPx - inset).coerceAtLeast(0f)
            val irc = androidx.compose.ui.geometry.CornerRadius(irPx, irPx)
            drawRoundRect(
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (dark) 0.22f else 0.62f),
                    0.45f to Color.White.copy(alpha = if (dark) 0.06f else 0.16f),
                    1f to Color.White.copy(alpha = if (dark) 0.10f else 0.26f)
                ),
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(iw, ih),
                cornerRadius = irc,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8f * density)
            )
            drawRoundRect(
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (dark) 0.05f else 0.14f),
                    0.5f to Color.Transparent
                ),
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size(iw, ih * 0.55f),
                cornerRadius = irc
            )
        }
        drawContent()
    }
}

/**
 * 纯绘制玻璃（无 backdrop 采样）—— 给「画在图片/地图上」或预览环境用的兜底。
 *
 * 保留这个是因为有些位置底图本身就是图片（比如分享卡 Canvas 直绘），
 * 那里没有 Compose 图层可采样，只能用画出来的玻璃。
 */
fun DrawScope.drawGlassFallback(
    cornerPx: Float,
    dark: Boolean,
    alpha: Float = 0.92f
) {
    val r = androidx.compose.ui.geometry.CornerRadius(cornerPx, cornerPx)
    val top = if (dark) Color(0xFF0E1520) else Color.White
    val bot = if (dark) Color(0xFF1B2537) else Color(0xFFEFF4FC)
    drawRoundRect(
        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
            0f to top.copy(alpha = alpha),
            1f to bot.copy(alpha = alpha)
        ),
        cornerRadius = r
    )
    drawRoundRect(
        color = Color.White.copy(alpha = if (dark) 0.16f else 0.85f),
        cornerRadius = r,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2f * density)
    )
    drawRoundRect(
        color = if (dark) Color.Black.copy(alpha = 0.22f)
        else Color(0xFF2B4A6B).copy(alpha = 0.10f),
        cornerRadius = r,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.5f * density)
    )
}
