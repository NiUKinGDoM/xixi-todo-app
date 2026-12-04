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
val LocalOverlayClose = androidx.compose.runtime.compositionLocalOf<() -> Unit> { {} }

/**
 * ★★2026-11-05「一镜到底」的起点 —— 最后一次手指按在屏幕的哪个位置（0..1）。
 *
 * 金标联盟那套 SharedView Kit 是系统级共享元素，个人项目接不了；
 * 但它的**观感**可以自己实现：让弹窗从"你点的那个位置"长出来，而不是从屏幕正中胀开。
 * MainActivity 在根布局用 Initial pass 记录每一次按下的坐标（不消费事件，不影响任何点击），
 * 弹窗把它当 transformOrigin 用。
 */
object OverlayOrigin {
    var fx = 0.5f
    var fy = 0.5f
}

val LocalOverlayCount = androidx.compose.runtime.compositionLocalOf {
    androidx.compose.runtime.mutableIntStateOf(0)
}

/** 当前打开着的浮层数量（保留给外部统计用） */
object OverlayOpen {
    val count = androidx.compose.runtime.mutableIntStateOf(0)
}

/**
 * 弹窗栈 —— 保证同一时刻屏幕上只有一个弹窗，且**下层能恢复**。
 *
 * ★★★2026-11-03 修一个致命 bug（用户：「足迹里怎么点不开记录了？」）：
 *
 *   上一版是 `top: String?`：后开的把 top 抢走，先开的就不绘制。
 *   但先开的那个**已经忘记了自己该重新出现** —— `top` 只在 DisposableEffect
 *   （只跑一次）里写，后开的关掉时把 top 置成 null，先开的发现
 *   `top != myId` 就 continue 返回，而它的 effect 再也不会重跑 ⇒
 *   **永久隐身**。上层 state 却还是非空，于是用户再怎么点都"点不开"。
 *   （实测：A 可见 → 开 B → 关 B → A 再也不出现。）
 *
 *   现在改成**真栈**：进入时 push、退出时 pop，只有栈顶绘制。
 *   上层 pop 掉之后，下一层自然又变回栈顶 → 一次访问就重新变可见。
 *   用 SnapshotStateList，所以"谁是栈顶"的变化会自动触发重组。
 */
object OverlayStack {
    private val ids = androidx.compose.runtime.mutableStateListOf<String>()
    private var seq = 0

    fun nextId(): String = "ov-" + (seq++)

    /** 新弹窗进来：压到栈顶（重复压会先移除再压，保证唯一） */
    fun push(id: String) {
        if (ids.contains(id)) ids.remove(id)
        ids.add(id)
    }

    /** 弹窗离开：从栈里摘掉，下面那个自动回到栈顶 */
    fun pop(id: String) {
        ids.remove(id)
    }

    /** 是不是当前唯一该画的那个 */
    fun isTop(id: String): Boolean = ids.lastOrNull() == id

    /** 给测试/自诊用：当前栈深 */
    fun depth(): Int = ids.size
}


/**
 * ★玻璃浮层（Glass Overlay）—— 用同窗口 Box 替代 Dialog。
 *
 * 为什么不用 Dialog：Dialog 是**独立 Window**，采不到主窗口背景 ⇒ 弹窗只能靠
 * 「高不透明度」伪装成玻璃，看起来就是块灰板。
 *
 * ── 材质（2026-11-02 换 backdrop 库后）──────────────────────
 * 弹窗玻璃采样 [LocalContentBackdrop]（整页内容）：
 * 滚到底下的记录列表会被真实弯折 + 色散 + 高斯模糊，这才是液态玻璃。
 *
 * ★★★关键：弹窗会给自己的内容**导出**一份 backdrop（dialogBackdrop）。
 * 弹窗里的按钮（「保存」「取消」）通过 [LocalLiquidBackdrop] 拿到的是这一份，
 * 所以按钮折射的是「弹窗自己的底」——
 * 而不是把弹窗背后那 18 行列表折进小小的按钮里（那个效果非常丑，像开了个窥视窗）。
 *
 * @param maxHeightFraction 高度上限（占屏高比例）。长列表弹窗必须限高 ——
 *        否则内容会把卡片撑到贴满上下边缘，按钮被挤出屏幕（Web 版统一 72vh）。
 */
/**
 * 「当前已经在一个弹窗里」标记。
 *
 * ★★★2026-11-05 修 bug（用户：「照片和灯箱部分的删除键，按了没有弹窗」）
 *
 *   根因是**弹窗套弹窗**在 Compose 里的两个硬限制：
 *     ① 外观层的 content 画在卡片内部，而卡片有 `.clip(圆角)` + `heightIn(max=72%屏高)`，
 *        所以内层弹窗被**裁掉 + 挤在卡片那一小块**里；
 *     ② 更致命的是 OverlayStack：内层一 push，外层 `isTop` 变 false 就整棵 `return`，
 *        而内层恰好是外层的子节点 ⇒ **跟着一起不画了**。
 *        ⇒ 点了删除、状态也确实置了、内层也确实组合了，屏幕上什么都没有。
 *
 *   修法：内层不改架构，只换宿主 —— 检测到自己已在弹窗里，就把自己塞进独立窗口（Popup）
 *   全屏渲染，并且**不参与 OverlayStack**（不 push、不 pop、不改 OverlayOpen 计数）。
 *   这样外层照常画、内层浮在上面，关掉内层外层自然还在。
 */
val LocalInOverlay = androidx.compose.runtime.compositionLocalOf { false }

/**
 * 嵌套弹窗该用哪种宿主渲染。
 *
 * ★★★2026-11-05 第二版（用户：「灯箱点删除还是没显示确认框」+「照片角上的 × 显示了但严重偏移」）
 *
 *   第一版只有一种做法：只要「在弹窗里」就塞 Popup。两个后果：
 *     ① **偏移**：Popup 的尺寸我用了 `screenWidthDp/screenHeightDp`（含状态栏/导航栏），
 *        而 Popup 窗口本身只有应用可用区域 ⇒ 内容比窗口大，居中点被推下去一大截。
 *     ② **灯箱里完全不显示**：灯箱本身就是 Dialog（一个窗口），在 Dialog 的窗口里再开
 *        Popup，等于在一个弹窗窗口上再挂一个窗口 —— 层级/锚点都不稳，实测什么都不出来。
 *
 *   所以分两种宿主：
 *     · [OverlayHostMode.WINDOW]（默认）：内容在**弹窗卡片内部**（有圆角裁剪 + 72% 限高），
 *       必须换独立窗口才不被裁 —— 照片网格的 × 就是这种。
 *     · [OverlayHostMode.INLINE]：内容已经在**全屏容器**里（灯箱那个 Dialog 是全屏、
 *       不裁剪），直接就地画在最上层即可，不要再套窗口。
 *       由灯箱通过 `LocalOverlayHost` 声明。
 */
enum class OverlayHostMode {
    WINDOW,
    INLINE,
}

val LocalOverlayHost = androidx.compose.runtime.compositionLocalOf { OverlayHostMode.WINDOW }

@Composable
fun GlassOverlay(
    onDismiss: () -> Unit,
    maxWidthFraction: Float = 0.90f,
    corner: Int = 24,
    maxHeightFraction: Float = 0.80f,
    bottomClose: Boolean = true,
    content: @Composable () -> Unit
) {
    val nested = LocalInOverlay.current
    val host = LocalOverlayHost.current

    if (nested) {
        if (host == OverlayHostMode.INLINE) {
            // 全屏容器里（灯箱）：就地画，不建窗口、不入栈。
            // 这里给厚一点的膜 —— 灯箱背后是纯黑 + 照片，没有主窗口那层背景模糊，
            // 0.58 的白膜压在黑底上会变成半透明的灰块，字反而不清楚。
            GlassOverlayImpl(
                onDismiss = onDismiss,
                maxWidthFraction = maxWidthFraction,
                corner = corner,
                maxHeightFraction = maxHeightFraction,
                bottomClose = bottomClose,
                participateInStack = false,
                opaqueVeil = true,
                content = content
            )
            return
        }
        // 弹窗卡片内部：必须换独立窗口，否则被卡片裁掉、还会被外层"只画栈顶"带走
        val win = androidx.compose.ui.platform.LocalWindowInfo.current
        val dens = androidx.compose.ui.platform.LocalDensity.current
        val cfg = androidx.compose.ui.platform.LocalConfiguration.current
        val cs = win.containerSize
        // ★用 window 的 containerSize（应用可用区域），不要用 screenWidthDp ——
        //   后者含状态栏/导航栏，内容会比 Popup 窗口大，居中被推下去一大截（就是那个"严重偏移"）。
        val wDp = if (cs.width > 0) with(dens) { cs.width.toDp() } else cfg.screenWidthDp.dp
        val hDp = if (cs.height > 0) with(dens) { cs.height.toDp() } else cfg.screenHeightDp.dp

        androidx.compose.ui.window.Popup(
            alignment = Alignment.TopStart,
            properties = androidx.compose.ui.window.PopupProperties(
                focusable = false,
                clippingEnabled = false
            )
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalInOverlay provides true,
                LocalOverlayHost provides OverlayHostMode.WINDOW,
                com.xixi.todo.nativeapp.ui.liquid.LocalInContentLayer provides false
            ) {
                // 必须显式给尺寸：Popup 的父约束是无限制的，fillMaxSize 会塌成 0
                Box(Modifier.width(wDp).height(hDp)) {
                    GlassOverlayImpl(
                        onDismiss = onDismiss,
                        maxWidthFraction = maxWidthFraction,
                        corner = corner,
                        maxHeightFraction = maxHeightFraction,
                        bottomClose = bottomClose,
                        participateInStack = false,
                        content = content
                    )
                    // ★2026-11-16 用户：「打开弹窗之后 toast 被弹窗盖住」。
                    //   嵌套弹窗是**独立 Popup 窗口**，主窗口里的 ToastHost 永远被它盖住。
                    //   所以在这个窗口内部再画一个 —— 放在 GlassOverlayImpl 之后 = 盖在弹窗之上。
                    //   两个 host 同时读 AppToast.message：外面那个被弹窗挡着看不见，
                    //   里面这个可见；关掉弹窗后只剩外面那个，行为一致。
                    com.xixi.todo.nativeapp.ui.AppToastHost()
                }
            }
        }
        return
    }
    GlassOverlayImpl(
        onDismiss = onDismiss,
        maxWidthFraction = maxWidthFraction,
        corner = corner,
        maxHeightFraction = maxHeightFraction,
        bottomClose = bottomClose,
        participateInStack = true,
        content = content
    )
}

@Composable
private fun GlassOverlayImpl(
    onDismiss: () -> Unit,
    /**
     * ★已失效（2026-11-03）：弹窗宽度全站统一为 min(92% 屏宽, 400dp)。
     *   保留参数只为不改 23 个调用点 —— 新代码不用再传。
     */
    @Suppress("UNUSED_PARAMETER") maxWidthFraction: Float = 0.90f,
    /** 已失效：圆角固定 20（见上） */
    @Suppress("UNUSED_PARAMETER") corner: Int = 24,
    /** 已失效：高度上限统一 86% 屏高（短内容自己会缩，不影响） */
    @Suppress("UNUSED_PARAMETER") maxHeightFraction: Float = 0.80f,
    /**
     * 底部要不要自动挂「关闭」按钮。
     *
     * ★2026-11-03：用户要求弹窗收口统一成底部关闭按钮、右上角 ✕ 全部去掉。
     *   绝大多数弹窗直接用默认 true 就行；
     *   本身已有操作行的（确认框的 取消/确认、详情页的 编辑/删除、表单的 取消/保存）传 false，
     *   否则会出现「关闭 + 取消」两个同义按钮。
     */
    bottomClose: Boolean = true,
    /** 是否参与弹窗栈：嵌套弹窗传 false（否则会把外层顶掉，见 LocalInOverlay 注释） */
    participateInStack: Boolean = true,
    /** 用更厚的膜：背后不是模糊背景而是黑底/照片时（灯箱里的确认框） */
    opaqueVeil: Boolean = false,
    content: @Composable () -> Unit
) {
    val dismissSource = remember { MutableInteractionSource() }
    val blockSource = remember { MutableInteractionSource() }

    // ★限高按屏高算，不能给死 dp：矮屏（折叠屏外屏 320×780）上死 dp 会溢出去
    val cfg = LocalConfiguration.current
    val screenH = cfg.screenHeightDp.dp
    // ★★2026-11-03 弹窗尺寸/位置统一（用户：「归类弹窗大小和位置的适配，现在问题还是很多」）
    //   Web 的规矩：遮罩 padding 20、卡片 max-width 400px、宽度按用途分三档、
    //   高度上限按屏高算并给上下留白。这里照抄，另外把屏幕可用高度先扣掉安全区，
    //   免得矮屏（外折叠 320×780）上弹窗贴边、按钮被手势条压住。
    val isDark = LocalIsDark.current

    // ★★★2026-11-04【第四版 · 真高斯模糊】
    //   背景层现在会在弹窗打开时做真 GPU 模糊（见 MainActivity 的 bgBlur），
    //   所以弹窗**不再需要靠白膜压住背后的字** —— 背后已经是一团柔和的色块。
    //   膜从 0.96 直接降到 0.56（深色 0.62）：背后那层糊掉的颜色透上来，
    //   这才是 Web `background: rgba(255,255,255,0.15) + backdrop-filter: blur()` 的观感。
    //
    //   ★降级保护：拿不到 GPU 模糊的机器（API<31 / 安全模式 / 截图测试）仍然走 0.96 厚膜，
    //    否则背后每一行字都会清晰地穿进弹窗，那是没法读的。
    // ★★2026-11-04 只要本机有 GPU 能力，背景就一定有那层模糊
    //   （由 MainActivity 的 overlayCount 层负责，弹窗只画膜）。
    //   拿不到 GPU 模糊的机器（API<31 / 安全模式 / 截图测试）退回 0.96 厚膜。
    val bgBlurred = com.xixi.todo.nativeapp.ui.liquid.LiquidGlass.gpuEffectsUsable
    // 弹窗里已经有一层真模糊（见下面的 drawBackdrop），膜只负责"压住可读性"：
    //   0.58 / 0.64 —— 背后那团糊掉的颜色透上来，字仍然压得住。
    //   拿不到 GPU 模糊的机器（API<31 / 安全模式 / 截图测试）退回 0.96 厚膜，
    //   否则背后每一行字都会清晰地穿进弹窗。
    val veilAlpha = when {
        // 灯箱里的确认框：背后是黑底照片，没有背景模糊，必须用厚膜
        opaqueVeil && isDark -> 0.94f
        opaqueVeil -> 0.92f
        bgBlurred && isDark -> 0.64f
        bgBlurred -> 0.58f
        isDark -> 0.97f
        else -> 0.96f
    }

    val pageBackdrop = LocalContentBackdrop.current

    // ★★2026-11-03 一次只显示一个弹窗（用户：「不许两个弹窗盖弹窗」）
    //   后开的压到栈顶，先开的不绘制；后开的一关，先开的**自动回到栈顶重新出现**
    //   （旧的 top 单值版做不到"回来"，会让先开的永久隐身 —— 见 OverlayStack 注释）。
    // ★★2026-11-04 首帧就入栈 —— 原来 `remember { nextId() }` + DisposableEffect 里 push，
    //   导致**第一帧 onTop 一定是 false**（栈里还没自己），弹窗闪一帧空白再出来。
    //   现在在 remember 里同步入栈，第一帧就是栈顶。
    // 嵌套弹窗（在自己的 Popup 窗口里）**不参与栈**：
    //   它本来就是盖在外层之上的独立窗口，再入栈会把外层顶掉（那正是本次 bug 的成因）。
    val myId = remember {
        if (!participateInStack) "" else OverlayStack.nextId().also { OverlayStack.push(it) }
    }
    // 读 isTop 会订阅 SnapshotStateList ⇒ 栈一变就重组，不会卡在"隐身"状态
    val onTop = !participateInStack || OverlayStack.isTop(myId)
    androidx.compose.runtime.DisposableEffect(myId) {
        if (participateInStack) { OverlayOpen.count.intValue++ }
        // 栈位置已在 remember 里压好（见上），这里只负责退出时摘掉
        onDispose {
            if (participateInStack) {
                OverlayOpen.count.intValue--
                OverlayStack.pop(myId)
            }
        }
    }
    if (!onTop) return

    // ★★2026-11-04 入场动画：0.94× → 1× 轻微弹一下 + 淡入。
    //   一是质感，二是**明确的"打开了"反馈** —— 用户报「点了按钮没反应」，
    //   而实测点击链路是通的；弹窗之前是"啪"地直接出现、和白底页面几乎同色，
    //   这一下弹出能让人立刻知道点到了。
    val appear = remember { androidx.compose.animation.core.Animatable(0f) }
    // ★★★2026-11-04 弹窗里的"真背景模糊"（第五次尝试，这次走位图路线）
    //
    //   弹窗刚组合出来的那一帧，`appear` 还是 0 ⇒ graphicsLayer 的 alpha 只有 0.02，
    //   此时调用 `view.draw(canvas)` 抓到的窗口位图**几乎是干净的背景**。
    //   抓完把这张图降采样到 1/24 再交给 Compose 拉伸铺满弹窗 ——
    //   "降采样再放大"本身就是一种廉价高斯，出来就是一片柔和色块（= 磨砂玻璃）。
    //   全程不用 RenderEffect / shader / 离屏，所以这台机器上不会崩。
    androidx.compose.runtime.LaunchedEffect(Unit) {
        // ★2026-11-05 入场重调（用户：「优化一下弹窗动画」）：
        //   0.94→1 的弹一下太"弹"，收尾会抖两下。改成更稳的 0.90→1，
        //   阻尼 0.72 / 刚度 460 —— 有升起的手感，但不回弹过头。
        appear.animateTo(
            1f,
            androidx.compose.animation.core.spring(
                dampingRatio = 0.72f,
                stiffness = 460f
            )
        )
    }

    // ★★★2026-11-05 退场动画（「一镜到底」的另一半：返回时收回）
    //
    //   以前所有关闭路径都是"啪"地消失 —— 展开有动画、收回没有，
    //   观感上是半截的。现在点空白 / 返回键 / 底部关闭都先播 130ms 的收拢，
    //   再真正关掉。
    //   ★内容里的「取消 / 保存」按钮仍走调用方自己的 onDismiss（它们本来就要立刻生效），
    //     不做拦截 —— 否则保存成功还要等 130ms，反而黏。
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var closing by remember { androidx.compose.runtime.mutableStateOf(false) }
    val closeWithAnim: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                runCatching {
                    appear.animateTo(
                        0.86f,
                        androidx.compose.animation.core.tween(
                            durationMillis = 130,
                            easing = androidx.compose.animation.core.FastOutLinearInEasing
                        )
                    )
                }
                onDismiss()
            }
        }
    }

    // 返回键必须关弹窗，不能退 App（注册顺序放这里不影响功能）
    BackHandler(enabled = true) { closeWithAnim() }

    // ★★★2026-11-02 去掉弹窗自己的 exported backdrop：
    //   它会在 draw 阶段「在离屏层内部再 record 一个离屏层」—— 这是嵌套离屏，
    //   叠加 blur 的 RenderEffect 后，真机 GPU 极易崩。
    //   表现正是用户报的：点带弹窗的选项 → 弹窗还没显示出来 → 直接闪退。
    //   代价：弹窗内的按钮玻璃改为采样页面背景（不再是弹窗自己的底），
    //   视觉差异很小（按钮本来就是薄的），但少一层离屏 = 少一个崩溃源。

    // ★★★2026-11-04【搬家】页面内弹窗 → 借一个独立窗口渲染
    //
    //   问题：记录页 / 计划页 / 概览页 / 设置页里有一批弹窗是直接写在页面 composable
    //   内部的，它们本身就在 [LiquidBackdropHost] 录制的子树里 ⇒
    //   ① 采样自己的纹理（每帧把自己再糊一遍，几帧后成糊块）
    //   ② 就算不采样，也被外面那层整页模糊盖住
    //   所以这些弹窗一直拿不到 Web 的 backdrop-filter。
    //
    //   搬家方式：**不改任何调用点、不动业务状态**，只在这里换一个宿主窗口 ——
    //   `Dialog` 是独立 Window，它的内容不参与宿主窗口的 RenderNode 录制，
    //   于是弹窗终于"站在采样源之外"，可以直接采样 contentBackdrop 做真模糊；
    //   而它自己的位置/尺寸/层级完全不变（全屏、居中、zIndex 照旧）。
    //
    //   安全阀：
    //     · 只在 gpuEffectsUsable 的机器上搬（拿不到 GPU 效果的机器维持原样）
    //     · dimAmount = 0 ⇒ 弹窗外面一丝都不压暗（用户定的规矩：背景不许变色）
    //     · dismissOnBackPress = false + 保留原来的 BackHandler ⇒ 返回键行为不变
    val inContentLayer = com.xixi.todo.nativeapp.ui.liquid.LocalInContentLayer.current
    val body: @Composable () -> Unit = {
        OverlayBody(
            onDismiss = onDismiss,
            bottomClose = bottomClose,
            content = content,
            isDark = isDark,
            veilAlpha = veilAlpha,
            bgBlurred = bgBlurred,
            appear = appear.value,
            onRequestClose = closeWithAnim,
            screenH = screenH,
            pageBackdrop = pageBackdrop,
            dismissSource = dismissSource,
            blockSource = blockSource
        )
    }
    if (inContentLayer && com.xixi.todo.nativeapp.ui.liquid.LiquidGlass.gpuEffectsUsable) {
        // 用 Popup 而不是 Dialog：Dialog 会带一层 0.32 的黑色 dim（用户明确不许背景变色），
        // 而 Compose 的 DialogProperties 不开放 dimAmount；Popup 天生没有 dim，
        // 也不会抢占返回键（focusable = false ⇒ 返回键仍由主窗口的 BackHandler 处理）。
        androidx.compose.ui.window.Popup(
            alignment = Alignment.TopStart,
            properties = androidx.compose.ui.window.PopupProperties(
                focusable = false,
                clippingEnabled = false
            )
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                com.xixi.todo.nativeapp.ui.liquid.LocalInContentLayer provides false
            ) {
                // ★必须显式给全屏尺寸：Popup 的父约束可能是 UNSPECIFIED，
                //   里面的 fillMaxSize() 会塌成 0（弹窗就"看不见"了）。
                Box(
                    Modifier
                        .width(cfg.screenWidthDp.dp)
                        .height(cfg.screenHeightDp.dp)
                ) { body() }
            }
        }
    } else {
        body()
    }
}

