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
fun Modifier.glassStatic(
    corner: Int = 12,
    pressed: Boolean = false,
    /** 白膜厚度：弹窗要压正文，必须给够（0.4 以上）；按钮给 0 即可 */
    veil: Float = 0f,
    /**
     * ★平面模式（2026-11-02 用户：「弹窗先弄成平面的吧，现在这个虚假立体感不好看」）
     *
     * true 时只画一层填充 + 一条极细的边，**去掉**顶部漫反射带、内壁棱、轮廓暗线、按下提亮。
     * 之前那些层次叠在一起，在弹窗这么大的面积上会显得"鼓起来一块"，很假。
     * 平面模式就是干净的一张半透明卡片 —— 该有的边界有，不该有的光影全不要。
     */
    flat: Boolean = false,
    /**
     * 危险操作（2026-11-02，对齐 Web 版 `.check-go-btn`）：
     * 极淡红底 + 0.9 红边框 + 红字 —— 这是 Web 版区分"重要性"的唯一手段，
     * 用在「抹掉所有足迹」「删除」「清空」这类不可恢复的操作上。
     */
    danger: Boolean = false,
    /**
     * 危险 + 实心：对齐 Web `.confirm-btn-delete`
     * （rgba(239,68,68,0.85) 实心红 + 白字）。用于「确认删除」这类**最终**破坏性确认。
     * 普通行内删除仍用 danger（淡红底 + 红边 + 红字 = Web `.check-go-btn`）。
     */
    solidDanger: Boolean = false,
    /**
     * 正向操作（完成 / 恢复 / 确认）：淡绿底 + 绿边。
     * 对应 Web 版计划详情里「完成了 ✓」那套绿色系（rgba(22,163,74)）。
     */
    positive: Boolean = false
): Modifier = composed {
    val isDark = LocalIsDark.current
    this
        .graphicsLayer {
            val s = if (pressed) 0.97f else 1f
            scaleX = s
            scaleY = s
        }
        .drawWithContent {
            val w = size.width
            val h = size.height
            if (w > 0.5f && h > 0.5f) {
                val cr = androidx.compose.ui.geometry.CornerRadius(corner.dp.toPx(), corner.dp.toPx())
                val outline = Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, cr))
                }
                clipPath(outline) {
                    if (flat) {
                        // ── 平面模式：一层填充而已 ──────────────────
                        // 不透明度给得比玻璃高（0.82/0.88）：用户要"背景再模糊一点"，
                        // 但自绘没法真模糊，只能用更实的底色把背后的字压下去，
                        // 观感上等同于"糊住了"。
                        if (solidDanger) {
                            // 实心红：Web `.confirm-btn-delete`
                            //   background: rgba(239,68,68,0.85); border: rgba(239,68,68,0.95); color: #fff
                            drawRoundRect(
                                color = if (isDark) DangerRed.copy(alpha = 0.90f)
                                else Color(0xFFEF4444).copy(alpha = 0.85f),
                                cornerRadius = cr
                            )
                        } else if (danger) {
                            // 行内危险：极淡红底（Web `.check-go-btn` = rgba(254,226,226,0.08) + 0.9 红边）
                            drawRoundRect(
                                color = if (isDark) Color(0xFF460F14).copy(alpha = 0.20f)
                                else Color(0xFFFEE2E2).copy(alpha = 0.45f),
                                cornerRadius = cr
                            )
                        } else if (positive) {
                            // 正向：Web 「完成了 ✓」= rgba(22,163,74,0.16) 底 + rgba(22,163,74,0.5) 边
                            drawRoundRect(
                                color = if (isDark) Color(0xFF052E16).copy(alpha = 0.30f)
                                else Color(0xFF16A34A).copy(alpha = 0.16f),
                                cornerRadius = cr
                            )
                        } else {
                            // ★★★2026-11-03 重大修正（用户三次说「按钮/弹窗没按 Web 来、没有通透感」）
                            //
                            //   真因就在这两行：原来是 **base 0.86 + veil×0.14** ——
                            //   也就是说不管 veil 传多少，底色永远是 **86%~91% 的白**，
                            //   一块实心白板。Web 的 `.glass-btn` 是 rgba(255,255,255,0.10)，
                            //   `.confirm-modal-content` 才 0.15 —— 差了一个数量级。
                            //
                            //   现在 **veil 直接当不透明度用**：传 0.10 就是 10% 白，
                            //   背景的光斑、卡片、文字都能透上来，这才叫玻璃。
                            //   （浅色模式下页面底色本来就接近白，0.10~0.16 的薄膜压得住文字；
                            //     深色模式同理，0.18 的深蓝膜也够）
                            val fill = veil.coerceIn(0f, 0.95f)
                            drawRoundRect(
                                color = if (isDark) Color(0xFF182234).copy(alpha = fill)
                                else Color.White.copy(alpha = fill),
                                cornerRadius = cr
                            )
                        }
                        // 边线：危险操作用 0.9 的红边（Web 版就是这个浓度），普通用中性边
                        //
                        // ★★2026-11-04 用户：「所有的按钮，都加上点描边，现在描边太浅了」
                        //   原来普通按钮是 `0x0F172A @ 0.07`（7% 墨色）—— 在浅色页面/浅色弹窗上
                        //   基本等于没有边，一整排按钮看起来就是几团白雾（尤其「关闭」「取消」这种
                        //   纯中性按钮，跟背景糊在一起）。
                        //   现在给到 0.20（浅）/ 0.22（深），仍是 1dp 细线、不抢戏，但边界清清楚楚。
                        drawRoundRect(
                            color = when {
                                solidDanger -> Color(0xFFEF4444).copy(alpha = 0.95f)
                                danger && isDark -> Color(0xFFF87171).copy(alpha = 0.90f)
                                danger -> DangerRed.copy(alpha = 0.90f)
                                positive && isDark -> Color(0xFF4ADE80).copy(alpha = 0.55f)
                                positive -> Color(0xFF16A34A).copy(alpha = 0.50f)
                                // ★2026-11-04 第二次加深（用户：「边框颜色可以再深一点」）
                                isDark -> Color.White.copy(alpha = 0.34f)
                                else -> Color(0xFF0F172A).copy(alpha = 0.30f)
                            },
                            cornerRadius = cr,
                            style = Stroke(width = 1.dp.toPx())
                        )
                        if (pressed) {
                            drawRect(color = Color.White.copy(alpha = 0.10f))
                        }
                        return@clipPath
                    }

                    // 本体：上亮下暗
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (isDark) 0.10f else 0.22f),
                            0.5f to Color.White.copy(alpha = if (isDark) 0.04f else 0.09f),
                            1f to Color.White.copy(alpha = if (isDark) 0.06f else 0.14f)
                        ),
                        cornerRadius = cr
                    )
                    // 顶部漫反射带
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (isDark) 0.20f else 0.42f),
                            0.35f to Color.Transparent
                        ),
                        cornerRadius = cr
                    )
                    // 外沿 1dp
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (isDark) 0.24f else 0.55f),
                            1f to Color.White.copy(alpha = if (isDark) 0.10f else 0.24f)
                        ),
                        cornerRadius = cr,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    // 轮廓暗线：白玻璃压白背景要靠它定形
                    drawRoundRect(
                        color = Color.Black.copy(alpha = if (isDark) 0.16f else 0.08f),
                        cornerRadius = cr,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    // 白膜：弹窗必须靠它顶住正文（背后内容会清晰透出来，没有模糊兜底）
                    if (veil > 0f) {
                        drawRoundRect(
                            color = if (isDark) Color(0xFF0B1220).copy(alpha = veil)
                            else Color.White.copy(alpha = veil),
                            cornerRadius = cr
                        )
                    }
                    // 按下提亮
                    if (pressed) {
                        drawRect(color = Color.White.copy(alpha = if (isDark) 0.06f else 0.12f))
                    }
                }
            }
            this@drawWithContent.drawContent()
        }
}

/**
 * 静态厚玻璃 —— 本机跑不了 GPU 效果链时的兜底（软件渲染 / API 30 及以下）。
 *
 * 没有模糊可用时，半透白是顶不住的：背后的字会变成「淡淡的但清清楚楚的影子」，
 * 比全透还难看（字形完整、对比度低）。所以直接做到近实心（≥0.92），
 * 玻璃感全部交给棱、高光、色散去表达 —— 宁可「厚玻璃」，也不要「糊字」。
 */
internal fun Modifier.staticGlassSurface(
    corner: Int,
    dark: Boolean,
    veil: Float,
    tint: Color,
    tintAlpha: Float,
    pressed: Boolean
): Modifier {
    val shape = RoundedCornerShape(corner.dp)
    return this
        .shadow(
            elevation = 10.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.30f else 0.05f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.40f else 0.09f)
        )
        .clip(shape)
        .drawWithContent {
            drawGlassFallback(
                cornerPx = corner.dp.toPx(),
                dark = dark,
                // ★0.96 起：实测 0.92 时背后列表的字还是「淡淡的但清清楚楚」，
                //   比全透更难看（字形完整、对比度低）。没有模糊就只能压到接近实心。
                alpha = veil.coerceIn(0.96f, 0.98f)
            )
            if (tintAlpha > 0f) {
                drawRect(color = tint.copy(alpha = tintAlpha * 0.5f))
            }
            if (pressed) {
                drawRect(color = Color.White.copy(alpha = if (dark) 0.06f else 0.12f))
            }
            drawContent()
        }
}

// ★默认高光已统一在上面那份「加强版」（width 1.2dp / intensity 0.62），这里不再重复声明。


/**
 * ★按钮 / 小件液态玻璃。
 *
 * 用 [LocalLiquidBackdrop] 就近取样：
 *   · 页面里的按钮 → 采样 bgBackdrop（纯背景），折射出背景的颜色，不串内容
 *   · 弹窗里的按钮 → 采样弹窗导出的 dialogBackdrop（见 GlassOverlay）
 *
 * 尺寸小，所以折射高度和模糊半径都按控件高度缩放 —— 6dp 的棱放在 40dp 的按钮上
 * 会直接把按钮糊死（这个坑在自研版踩过）。
 *
 * @param tint    强调色浅染（主操作传 AccentIndigo，危险操作传红）
 * @param strong  主操作：染色更重、棱更亮
 * @param flat    不要投影。列表行里的小圆点按钮用 —— 十几个投影叠在一起会显脏
 * @param pill    **胶囊形**（圆角 = 高度的 50%，两端是正半圆）。
 *                底栏选中态必须用这个：底栏本身 26dp 圆角在 ~58dp 高的条上已经是胶囊端，
 *                选中块如果是 12dp 圆角矩形，形状跟容器对不上，看着就是「一块方的」。
 */
