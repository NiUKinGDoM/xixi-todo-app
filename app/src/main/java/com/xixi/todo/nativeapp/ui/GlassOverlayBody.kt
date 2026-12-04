package com.xixi.todo.nativeapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Color
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.drawBackdrop
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xixi.todo.nativeapp.ui.liquid.LocalContentBackdrop
import com.xixi.todo.nativeapp.ui.liquid.glassStatic
import com.xixi.todo.nativeapp.ui.liquid.liquidGlassSurface
import com.xixi.todo.nativeapp.ui.theme.LocalIsDark

/**
 * ★★弹窗打开计数 —— 让**页面内容**在弹窗出现时做一次真模糊。
 *
 * 用户反复说的「弹窗没有 Web 那种通透感」，根因只有一个：
 *   Web 的 `.confirm-modal` 带 `backdrop-filter: blur(2px)`，背景被糊成一片色，
 *   所以弹窗只要 0.15 的白膜就能看清；
 *   原生弹窗拿不到背景模糊（离屏 + blur 在这个尺寸会崩，试过三轮），
 *   ⇒ 背后的列表每一行字都原样穿过来，只能靠把弹窗做成白板来压 —— 于是永远"太实"。
 *
 * 解法：既然弹窗不能采样背景，那就**让背景自己糊掉**。
 *   GlassOverlay 进出时给这个计数器 +1/-1，页面根节点据此加 `Modifier.blur`。
 *   API 31 以下 blur 是 no-op（自动降级成清晰背景，弹窗照样能用）。
 */
/**
 * ★★2026-11-05 弹窗内的「关闭」入口 —— 让内容里的按钮也能走**退场动画**。
 *
 * 背景：外部传进来的 onDismiss 一般是 `{ showX = false }`，调用后外层状态一变，
 * 整个 GlassOverlay 立刻从树上消失 ⇒ 没有退场动画。
 * 只有"点空白 / 返回键 / 底部关闭"走了 closeWithAnim，所以用户看到
 * 「有的弹窗有关闭动画，有的没有」。
 *
 * 现在把这个能力做成 CompositionLocal：弹窗内容里的「取消 / 关闭」按钮
 * 只要调 [LocalOverlayClose]，就会先收拢 130ms 再真正关闭。
 */
@Composable
internal fun OverlayBody(
    onDismiss: () -> Unit,
    bottomClose: Boolean,
    content: @Composable () -> Unit,
    isDark: Boolean,
    veilAlpha: Float,
    bgBlurred: Boolean,
    appear: Float,
    onRequestClose: () -> Unit,
    screenH: Dp,
    pageBackdrop: com.kyant.backdrop.Backdrop?,
    dismissSource: androidx.compose.foundation.interaction.MutableInteractionSource,
    blockSource: androidx.compose.foundation.interaction.MutableInteractionSource
) {
    Box(
        modifier = Modifier
            // ★2026-11-04 弹窗永远盖在同层所有东西之上（底栏/顶栏/悬浮搜索条）——
            //   万一有谁被后画就会把弹窗压住，用户看到的就是「点了按钮没反应」。
            .zIndex(1000f)
            .fillMaxSize()
            // ★★2026-11-03 遮罩大幅减淡（用户：「打开弹窗后，背景会变色，不要变了」）
            //
            //   一路演变：0.30(Web) → 0.34/0.62 → 0.78(深色)。
            //   每次都是为了让"薄玻璃弹窗"压得住背景、字看得清 —— 但代价是
            //   一开弹窗整个页面**换了一个色**（浅色白底被黑遮罩压成灰），
            //   用户看到的就是"背景变色"，非常跳。
            //
            //   ★★2026-11-03 第八版（用户：「打开任何弹窗都不要有什么遮罩，只显示弹窗就好了」）——
            //   遮罩彻底去掉：不压暗、不变色。点击空白关闭仍然保留（那一层 Box 照样铺满全屏接手势）。
            // Web：.confirm-modal padding 20 + 底部安全区
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .clickable(
                interactionSource = dismissSource,
                indication = null,
                onClick = onRequestClose
            )
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                // ★★★2026-11-03 弹窗尺寸**彻底归一**（用户第三次提：别大的大小的小）
                //
                //   Web 版其实只有**一套**规格：.confirm-modal-content
                //     max-width: 400px; width: 100%; border-radius: 20px; padding: 20px;
                //   不管确认框、编辑表单还是更新日志，宽度和圆角完全一样 ——
                //   只有"高度"随内容走（长文有 72vh 上限）。
                //
                //   所以这里也不再按 0.84/0.90/0.94 分三档：
                //     · 宽度：min(屏宽 × 0.92, 400dp) —— 小屏铺满边距，大屏不外扩
                //     · 圆角：20（固定）
                //     · 高度：内容自适应，上限 **82% 屏高**（表单字段多，72% 会把保存按钮切掉）
                //   传进来的 maxWidthFraction / corner / maxHeightFraction 全部不再生效，
                //   保留参数只是为了不改 23 个调用点。
                .fillMaxWidth(0.92f)
                .widthIn(max = 400.dp)
                .heightIn(max = screenH * 0.82f)
                // 入场：0.94 → 1 的轻微放大。
                // ★只动 scale，**不动 alpha** —— alpha<1 会让 Compose 给弹窗建一层离屏，
                //   而"弹窗尺寸的离屏层"在这台机器的 GPU 上历史上崩过三次（OOM/驱动）。
                //   缩放是合成期的变换，不需要离屏，安全。
                .graphicsLayer {
                    // ★从"最后按下的位置"展开/收回（一镜到底的观感）
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                        OverlayOrigin.fx.coerceIn(0f, 1f),
                        OverlayOrigin.fy.coerceIn(0f, 1f)
                    )
                    val a = appear.coerceIn(0f, 1f)
                    scaleX = 0.90f + 0.10f * a
                    scaleY = 0.90f + 0.10f * a
                    // ★★★2026-11-04 第三项：入场改成「从下往上 12dp 滑入 + 淡入」
                    //   抄 Web 的 `scale(0.8) translateY(20px)` → `scale(1) translateY(0)`。
                    //   缩放保留（只缩放不动 alpha 的旧理由已不成立：alpha 本来就在动），
                    //   加一点上滑，弹窗才有"升起来"的方向感，而不是原地胀大。
                    translationY = (1f - a) * 16.dp.toPx()
                    alpha = a
                }
                // ★★★最终方案（2026-11-02）：弹窗用**自绘玻璃**，不走 backdrop。
                //
                //   实测过三轮：
                //     ① 真 backdrop + refract  → 崩
                //     ② 真 backdrop + refract=0 → 还是崩
                //     ③ 自绘 glassStatic        → 正常
                //   ⇒ 与折射无关，是**尺寸**：弹窗 0.88 屏宽 × 0.86 屏高，
                //   在 3x 屏上约 2850×2100 ≈ 600 万像素；backdrop 采样 + 模糊各要一张
                //   这个尺寸的离屏位图（单张 ≈24MB），叠加直接 OOM。
                //   底栏只有 60dp 高、位图小十几倍，所以它没事。
                //
                //   自绘版没有真实背景模糊，但用「半透明白膜 + 顶部漫反射 + 边缘高光 +
                //   内壁棱 + 轮廓暗线」把玻璃的观感补齐 —— 背景是清晰透出的，
                //   不糊，反而比之前那版"糊成一团"更透亮。
                // ★★★2026-11-03 弹窗材质统一（用户第三次要求「所有弹窗设计语言保持一致」）
                //
                //  取 Web 版 .confirm-modal-content 的配方：
                //    · 圆角 20、内边距 20
                //    · 浅色：白 0.15 底 + 白 0.5 描边 / 深色：#101A30 0.32 + 蓝 0.18 描边
                //    · 标题 18~20 / 900，正文 14 / #1F2937（深 #D1D5DB）
                //
                //  ★★2026-11-03 第四次调透明度（用户：「弹窗太过于实了」）：
                //   Web 能给 backdrop-filter: blur(2px)，原生弹窗层不能做真模糊（会崩）。
                //   我上一版用「把膜加到 0.55 / 0.80」来硬补可读性 —— 结果是弹窗变成一块白板，
                //   背后什么都透不出来，用户一眼就嫌"太实"。
                //   现在改成 **薄膜 + 略深的遮罩**：
                //     · 膜 0.34 / 0.50 —— 背景色和形状能透上来，玻璃感回来
                //     · 遮罩 0.34 / 0.62 —— 靠外面这层压暗背景，而不是靠弹窗自己变白
                //   这样文字（深墨/浅墨）压上去依然够读，同时不是一块死白。
                // ★★★2026-11-03 不用 glassStatic 画膜了 —— 它和上面的 drawBackdrop 打架：
                //   两者都是 drawWithContent，嵌套之后膜的绘制被吞掉，弹窗就变成全透明
                //   （截图实锤：背后每一行字都直接穿过来）。改成最朴素的 background + border，
                //   绘制顺序确定，不再互相干扰。
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                // ★★★2026-11-03 最终：**不做背景模糊，用高浓度膜模拟磨砂**。
                //
                //   试过三条路：
                //     ① 全页 Modifier.blur  → 整个屏幕都糊了，用户直接否
                //     ② glassStatic(0.15)   → 背景清晰，背后每行字都穿过来，没法读
                //     ③ drawBackdrop+blur   → 它的 drawWithContent 会把后面所有背景绘制吞掉，
                //                              弹窗变成全透明（截图实锤），此路不通
                //   弹窗尺寸的离屏 + 模糊在真机上还会 OOM/崩（历史上试过三轮）。
                //   所以只能退到"磨砂感"：0.72/0.86 的白膜 —— 背后内容只剩一层淡淡的影子，
                //   既不是一块死白，也不会串字。
                // ★★★2026-11-03 第七版：用 **haze** 做真·弹窗内背景模糊。
                //   前面三条路全废（全页 blur / 薄膜 / drawBackdrop 吞绘制），
                //   haze 是项目本来就带的库（dev.chrisbanes.haze:0.7.3），专治这个：
                //   `hazeSource` 标记页面内容、`hazeEffect` 在弹窗上采样 + 高斯模糊。
                //   膜只要 0.15/0.30 就够 —— 背后已经糊成一片色。

                // ★★★2026-11-04 用户报「四个按钮点了没反应」——实测点击是好的，
                //   真正的问题是**弹窗看着像没出现**：浅色页面本身就是白底，
                //   弹窗是「白 0.84 膜 + 0.26 淡靛蓝描边」，边界几乎融进背景，
                //   于是点完只当"页面抖了一下"。
                //   现在：膜拉到 0.94（背后只剩一层极淡的影，不会有字穿上来），
                //   描边拉到 0.42，再加一层真投影 —— 弹窗清清楚楚"浮"在页面上。
                // ★★★2026-11-04【永久禁用 Modifier.shadow —— 白条的真凶，已实测确认】
                //
                //   症状：弹窗卡片内部靠上的位置，有一条 880×32px 的**纯白实心横条**，
                //   边缘是硬的（说明不是被模糊过的背景），换模糊半径、加雾都去不掉。
                //   根因：`Modifier.shadow(elevation = 30.dp, clip = false)` 紧接 `.clip(圆角)`
                //   —— 阴影的 RenderNode 和裁剪层叠加时，阴影层的底色被漏了出来（白）。
                //   删掉投影那一行，白条立刻消失（用户实测确认）。
                //
                //   ⇒ 以后**不要**再用 Modifier.shadow 给弹窗做投影。
                //   要立体感就用「边框 + 顶部高光」（现在这套），
                //   或者以后在卡片背后自绘一层低透明度圆角矩形（那种画法不会出 artifact）。
                // .shadow(
                //     elevation = 30.dp,
                //     shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                //     clip = false,
                //     ambientColor = Color.Black.copy(alpha = 0.34f),
                //     spotColor = Color.Black.copy(alpha = 0.46f)
                // )
                // 底色/膜的绘制挪到内容里（见下面的 ①②③ 层）——
                // 因为要先铺"模糊背景位图"，再铺膜，最后才是内容。
                // ★★2026-11-04 边框改成**透明白框**（用户：「改成和概览页最大那个框一样的，
                //   透明白框有高光就可以」）
                //
                //   之前是靛蓝 0.42 —— 那是"弹窗没背景模糊、白边融进白底"时的补救措施；
                //   现在弹窗里有真模糊、外面有 30dp 投影，边界本身站得住，就不需要染色了。
                //   白框和概览页的 `.glass-panel` 同一个语言：一条几乎无线条的亮边，
                //   靠"亮 + 高光"而不是"深"来分界。
                //   浅色 0.55（Web `.confirm-modal-content` 就是 rgba(255,255,255,.5)），
                //   深色 0.30（太亮会变成一圈刺眼的白线）。
                .border(
                    1.dp,
                    if (isDark) Color.White.copy(alpha = 0.30f)
                    else Color.White.copy(alpha = 0.55f),
                    androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
                )
                // 吃掉点击，避免穿透到遮罩触发关闭
                .clickable(interactionSource = blockSource, indication = null) { }
        ) {
            // ── 底：半透膜（模糊由 MainActivity 那层全屏背景层提供）──
            //
            // ★★★2026-11-04【最终版】弹窗不再自己采样背景。
            //
            //   试过三条路：① 自己 drawBackdrop 采样（顶层好用，页面内自采样糊成一团）
            //              ② 塞进 Popup 再采样（跨窗口画不出来，设置页一个都没有）
            //              ③ 整层 blur 包页面（弹窗一起被糊）
            //   最终选：**模糊在主窗口做一层**（MainActivity 的 overlayCount 那层），
            //   弹窗只是盖在上面的半透明卡片 —— 和 Web 的 DOM 结构一模一样：
            //   遮罩层负责 backdrop-filter，弹窗自身 background 只有 0.15。
            //
            //   所以这里只画膜，不碰 backdrop。膜 0.55 / 0.62：
            //   能透出背后那层糊掉的色块，字又压得住。
            Box(
                Modifier.matchParentSize().background(
                    if (isDark) Color(0xFF1B2740).copy(alpha = veilAlpha)
                    else Color.White.copy(alpha = veilAlpha)
                )
            )
            // ── ③ 内容 ──
            Box(Modifier.padding(20.dp)) {
            // ★★★2026-11-02 实测结论：弹窗里**不能**用 liquidGlassSurface，一条 30dp 的窄带也不行。
            //   试过两种尺寸（整块 0.88屏宽×0.86屏高、以及上下各 30dp 的窄带），
            //   全部崩；换成纯自绘 glassStatic 就正常。
            //   ⇒ 不是尺寸、不是内存，是 liquidGlassSurface 在**弹窗这个组合层级**里
            //     的 backdrop 采样/离屏路径有问题（底栏同样调用却没事，差别在父层级与对齐方式）。
            //   所以弹窗统一用自绘玻璃，靠「白膜 + 顶/底漫反射 + 边缘高光 + 内轮廓」
            //   把玻璃质感补齐；上下两条假的"折射亮边"由 glassStatic 内部自己画。
            if (bottomClose) {
                Column(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalOverlayClose provides onRequestClose,
                            LocalInOverlay provides true
                        ) { content() }
                    }
                    Spacer(Modifier.height(12.dp))
                    com.xixi.todo.nativeapp.ui.DialogCloseBar(onDismiss = onRequestClose)
                }
            } else {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalOverlayClose provides onRequestClose,
                    LocalInOverlay provides true
                ) { content() }
            }
            }

            // ── ④ 顶部边光（玻璃的上沿反光）──
            //
            // ★2026-11-04：背景糊掉之后，弹窗上沿和背景之间缺少"一道亮线"，
            //   整块看起来像浮在雾里。真玻璃的边缘一定比中间亮（光沿侧壁入射），
            //   这里用 6% 高度的一条白→透明渐变模拟，浅色 0.55、深色 0.18。
            //   和白描边一起构成"透明框 + 高光"，与概览页 `.glass-panel` 同一套语言。
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (isDark) 0.18f else 0.55f),
                            0.06f to Color.Transparent
                        )
                    )
            )
        }
    }
}
