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
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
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
object LiquidGlass {

    /**
     * ★总开关（设置页可关）。
     * 关闭后所有玻璃走 [emptyBackdrop]：只剩染色 + 高光，不采样任何背景 —— 零风险模式。
     */
    var enabled by mutableStateOf(true)

    /** 启动时调一次：强制开启（老版本偏好里可能存过 false） */
    fun init(ctx: android.content.Context) {
        enabled = true
        try {
            com.xixi.todo.nativeapp.data.Prefs.setBool(ctx, KEY_PREF, true)
        } catch (ignored: Throwable) {
        }
    }

    fun setEnabled(ctx: android.content.Context, v: Boolean) {
        enabled = v
        com.xixi.todo.nativeapp.data.Prefs.setBool(ctx, KEY_PREF, v)
    }

    private const val KEY_PREF = "liquid_glass_on"

    /** 能不能做真实折射（AGSL 需要 API 33）。只用于设置页显示当前档位。 */
    val shaderSupported: Boolean
        get() = Build.VERSION.SDK_INT >= 33

    /** 当前档位文案 —— 直接写在设置页副标题里，以后排障看这个就知道走到了哪一档 */
    fun tierLabel(): String = when {
        !enabled -> "已关闭（纯色卡片）"
        Build.VERSION.SDK_INT >= 33 -> "真实折射 + 磨砂"
        Build.VERSION.SDK_INT >= 31 -> "磨砂模糊"
        else -> "厚玻璃"
    }

    /** 玻璃当前应该采样哪个 backdrop。关掉开关或没给 backdrop 时用空 backdrop。 */
    fun resolve(backdrop: Backdrop?): Backdrop =
        if (!enabled || backdrop == null) emptyBackdrop() else backdrop

    /**
     * ★★折射 shader 在本机编不过时，永久跳过 lens（只留 blur）。
     *
     * 为什么需要这个：`lens()` 内部是 `RuntimeShader(AGSL)`，AGSL 是**设备上的编译器**
     * 现编的。同一个 shader 字符串，在不同 GPU 驱动 / 不同 Android 版本上成功率不一样：
     *   · Robolectric（JVM 上的 SkSL 编译器很老）→ cannot swizzle value of type 'shader'
     *   · 少数 OEM 的驱动 → 类似报错
     * 不兜住的话，一进页面就抛在 draw 阶段 ⇒ 整屏白。
     *
     * 用普通 @Volatile 而不是 state：它在绘制阶段写，写成 state 会「重组→重绘→再写」死循环。
     * 第一次失败后永久跳过，避免每帧都抛异常（每帧抛一次比不折射还慢）。
     */
    @Volatile
    private var lensBroken = false

    fun lensUsable(): Boolean = !lensBroken && Build.VERSION.SDK_INT >= 33

    fun markLensBroken() {
        lensBroken = true
    }

    /**
     * ★本机能不能跑「GPU 效果链」（RuntimeShader / RenderEffect）。
     *
     * 两个门槛：
     *   ① API 31+ —— RenderEffect 模糊从这里开始
     *   ② **不是软件渲染** —— RuntimeShader 要求硬件加速画布。
     *      Robolectric（JVM 上的截图测试）就是软件 Canvas，一画就抛
     *      「Software rendering doesn't support RuntimeShader」。
     *
     * 不满足时整块玻璃退回「画出来的厚玻璃」（渐变 + 描边 + 高光）：
     * 视觉降级但完全不碰 GPU，任何环境都不会崩。
     */
    /**
     * ★★安全模式开关（2026-11-02）：连续启动崩溃后由 CrashGuard 打开，
     * 全站玻璃退回静态绘制 —— 没有好看的效果了，但绝对不会再闪退。
     */
    @Volatile
    var forceStatic: Boolean = false

    val gpuEffectsUsable: Boolean
        get() = !forceStatic && !isRobolectricEnv && Build.VERSION.SDK_INT >= 31

    /** 截图测试跑在 Robolectric 上（软件画布，没有真实 GPU） */
    private val isRobolectricEnv: Boolean by lazy {
        Build.FINGERPRINT.contains("robolectric", ignoreCase = true) ||
            Build.PRODUCT.contains("robolectric", ignoreCase = true) ||
            Build.HARDWARE.contains("goldfish")
    }
}

/**
 * 就近的 backdrop —— 玻璃从这里取"我要折射谁"。
 *
 * 层级约定：
 *   页面（内容层）里 → bgBackdrop（纯背景）
 *   弹窗内部       → 弹窗自己导出的 dialogBackdrop
 * 由 [com.xixi.todo.nativeapp.ui.GlassOverlay] 在弹窗内部覆盖。
 */
val LocalLiquidBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * 整页内容层的 backdrop —— **只有浮层（底栏 / 弹窗）用它**。
 *
 * 为什么和 [LocalLiquidBackdrop] 分开：页面里的卡片必须采样纯背景
 * （采样内容层＝采样到自己＝递归），而浮层就活在内容层之外，正是要折射内容。
 * 一个 local 装不下两种语义，所以两个。
 */
val LocalContentBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * ★★「我现在是不是活在内容层里面」—— 2026-11-04 新增，专治弹窗自采样。
 *
 * 为什么必须知道这件事：
 *   [LiquidBackdropHost] 会把**子树**录成 contentBackdrop。
 *   而项目里有十几个弹窗是挂在页面 composable 内部的
 *   （RecordListScreen / PlansScreen / OverviewScreen / SettingsScreen …），
 *   它们本身就是那棵子树的节点 ⇒ 一旦弹窗用 contentBackdrop 做背景模糊，
 *   就是在"采样包含自己的那张纹理"：第一帧还行，之后每帧都把我自己再糊一遍，
 *   几帧后整块变成一团越来越糊的色块 —— 用户看到的就是「模糊层盖住了屏幕」。
 *
 * 所以：host 内部提供 true，弹窗遇到 true 就退回不采样（实色膜），
 * 只有画在 host **之外**的顶层弹窗才享受真模糊。
 */
val LocalInContentLayer = compositionLocalOf { false }

/**
 * 内容层宿主：把 `content` 录进 [state] 这张图层，浮层玻璃才能采样到它。
 *
 * ⚠️ 玻璃浮层必须是它的**兄弟**（画在之后），不能是子节点 ——
 *    子节点会被一起录进去，形成自我折射。
 */
@Composable
fun LiquidBackdropHost(
    state: LayerBackdrop,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.layerBackdrop(state)) {
        CompositionLocalProvider(LocalInContentLayer provides true) { content() }
    }
}

/** 稳定的空 shape provider，避免每次重组都造新 lambda 把绘制缓存打掉 */
private val DefaultShadowProvider: () -> Shadow? = { Shadow.Default }
private val NoShadowProvider: () -> Shadow? = { null }
/**
 * ★边缘反射（2026-11-02 用户要求「反射再多一点」）
 *
 * `Highlight` 就是库给"镜面反光"的入口：沿轮廓描一圈带模糊的白，按角度做上下游衰减。
 *   · width      描边宽度 —— 越宽，那圈反光越"厚"，越像玻璃有棱
 *   · alpha      整体强度
 *   · intensity  光斑亮度（style 里）
 *   · falloff    衰减指数 —— 越小，光越往两侧铺开（不像一个点）
 *
 * 之前用的是 `Highlight.Default`（width 0.5dp、intensity 0.5），在浅色底上几乎看不见。
 * 现在整体加粗一倍、调亮 30%，让反光成为玻璃的主要"存在感"来源。
 */
internal val DefaultHighlightProvider: () -> Highlight? = {
    // ★2026-11-02 收薄：用户说「边边一层白色圈，太厚了，浅浅一层就好」。
    //   1.2dp → 0.7dp，intensity 0.62 → 0.48，只保留"贴着轮廓的一道细亮线"。
    Highlight(
        width = 0.7.dp,
        alpha = 1f,
        style = com.kyant.backdrop.highlight.HighlightStyle.Default(
            // ★backdrop 2.0.2：intensity 参数改成用 color 的 alpha 表达，亮度语义不变
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.48f),
            angle = 45f,
            falloff = 0.95f
        )
    )
}
private val NoHighlightProvider: () -> Highlight? = { Highlight.Plain }

/**
 * ★液态玻璃表面（浮层材质：底栏 / 弹窗）。
 *
 * @param backdrop 采样源。传 null 或 [LiquidGlass.enabled] 关掉时自动降级。
 * @param corner   圆角 dp
 * @param refract  **折射高度（dp）**。越大越像厚玻璃；8~12 是 iOS 26 的量级，
 *                 超过 16 边缘会开始像鱼眼。
 * @param frost    **白雾浓度（0~1）**，唯一控制"背后能不能看穿"的旋钮。
 *                 弹窗正文压在上面 → 0.8 以上；底栏 0.55~0.65；装饰件 0.3。
 *                 ★中心必须保持清透：可读性靠 blur 把背景糊成色块，不靠刷白漆。
 *                 （上一版做成 0.86 的奶白，方向完全反了）
 * @param pressed  按下时整体提亮
 * @param tint     玻璃自身的颜色浸润
 * @param topHighlight 顶部镜面高光。列表里一长条玻璃可以关掉，免得像塑料膜
 * @param exported 不为空时，这块玻璃会把"自己下面的合成结果"导出到它，
 *                 供内部子级玻璃采样（弹窗里的按钮就用这条路）
 */
fun Modifier.liquidGlassSurface(
    backdrop: Backdrop?,
    corner: Int,
    refract: Float = 10f,
    pressed: Boolean = false,
    tint: Color = Color(0xFFBFD4FF),
    tintAlpha: Float = 0.10f,
    topHighlight: Boolean = true,
    frost: Float = 0.62f,
    /** 实心膜厚度（0~1）。★内容容器（卡片）必须给到 0.5 以上，否则正文压在玻璃上读不清 */
    veilAlpha: Float = -1f,
    /**
     * ★★深度效果（2026-11-02 用户：「让底栏全部折射就可以，不用分区域了」）
     *
     * 传到 AGSL 的 `depthEffect`：折射不再只发生在"边缘一圈"，
     * 而是按整块的厚度做体积弯折 —— 中间也会跟着一起弯。
     * 底栏这种细长条必须要这个，否则看起来只有上下两条边在动，中间是一片平的。
     */
    depth: Boolean = false,
    /**
     * 投影。★★2026-11-02 追加：底栏/胶囊一律传 **null**。
     *
     * `Shadow.Default` 的半径是 **24dp** —— 比底栏本身（60dp 高）的一半还大。
     * 阴影向四周扩散 24dp，在细长条上上下两片直接叠在一起，
     * 在浅色页面上糊出来就是一大块**方形**灰影，而且会跟着重绘闪。
     * 这是"方块"最可能的真凶（之前几轮我一直在动裁剪和离屏，没碰过阴影）。
     */
    showShadow: Boolean = true,
    exported: LayerBackdrop? = null,
    /** 危险操作（红底红边），对齐 Web 版 .check-go-btn */
    danger: Boolean = false,
    /**
     * 边缘高光（那圈白边）的宽度，单位 dp。
     *
     * ★2026-11-06 用户：「把底栏和底栏按钮的白色边框调细一点」。
     * 默认 0.7dp 是给弹窗/卡片的（大面积玻璃需要一点棱才立得住）；
     * 底栏和胶囊这种细长条在 0.7dp 下白边会显得比玻璃本身还抢眼，
     * 传 0.42f 收成一道发丝线。传 0f 等于关掉边缘高光。
     */
    edgeWidth: Float = 0.7f,
    /**
     * 折射**位移量**（dp）。不传（<0）就按自动公式算（band × 1.1 或 1.5）。
     *
     * ★胶囊专用（2026-12-04）：官方 LiquidBottomTabs 的胶囊用的是
     *   `lens(10dp 位移, 14dp 带高)` —— 位移只有带高的 0.71 倍。
     *   自动公式算出来是 1.5 倍，胶囊里装着图标和文字时会被扯烂（字变成彩虹条）。
     *   而且位移越小，往外"捞"景物的距离越短：位移 > 11dp 就会把底栏下沿那条
     *   高光拽进胶囊里，底部出现一条亮带 + 彩虹碎点。
     */
    refractAmount: Float = -1f,
    /**
     * 色散（边缘彩虹）。默认开，是液态玻璃的招牌。
     * ★胶囊要关（2026-12-04）：胶囊里装的是 11sp 的文字和 24dp 的图标，
     *   细笔画上 3~4dp 的色散会把每个字都镶一圈彩边，看着像压坏的印刷品。
     *   几何弯折留着，彩虹去掉 —— 那才是"透过厚玻璃看字"的样子。
     */
    chromatic: Boolean = true,
    /**
     * ★backdrop 2.0.2 可用的官方效果：提升玻璃背后画面的色彩饱和度（vibrancy），
     *   官方 2.0.2 的 LiquidBottomTabs 示例底栏就开了它，玻璃看起来更"活"。
     *   默认关，避免影响现有玻璃；要开的调用点显式传 true。
     */
    vibrancy: Boolean = false,
    /**
     * ★内壁反光描边（贴着轮廓的一圈亮线：1.5dp 渐变 + 1dp 切口线）。
     * 默认开；底栏/胶囊要"无边框"观感时传 false 关掉这两道自绘描边。
     * 与 [edgeWidth] 无关：edgeWidth 管库的 Highlight，这里管库外自己画的描边。
     */
    innerRim: Boolean = true,
    /**
     * ★绘制层变换（2026-12-07）：缩放要放这里（库 drawBackdrop 的 layerBlock），
     * 不能放外层 graphicsLayer —— 外层只缩放玻璃外壳，采样进来的图标文字不跟着动，
     * 39% 放大时字会被裁掉一半。layerBlock 是库内部绘制层，连玻璃带采样内容一起缩放。
     */
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null
): Modifier = composed {
    val isDark = LocalIsDark.current

    // frost 给的是模糊，veil 给的是"这层玻璃有多不透明"——两者分开：
    // 卡片需要又糊又白（正文压在上面），浮层需要糊但不白（要看得见背后的内容）。
    val veil = if (veilAlpha >= 0f) veilAlpha else (0.04f + frost * 0.22f).coerceIn(0.04f, 0.30f)

    // ★本机跑不了 GPU 效果链（软件渲染 / API<31）→ 直接画一块厚玻璃，不碰 RuntimeShader。
    //   必须早退，不能"试一试然后 catch"：RuntimeShader 的报错发生在 Canvas 绘制里，
    //   抛出来时半块玻璃已经画到屏幕上了。
    if (!LiquidGlass.gpuEffectsUsable) {
        return@composed this.staticGlassSurface(corner, isDark, veil, tint, tintAlpha, pressed)
    }

    val bd = LiquidGlass.resolve(backdrop)
    val shape: Shape = remember(corner) { RoundedCornerShape(corner.dp) }
    val shapeProvider = remember(shape) { { shape } }

    // 效果链用 remember 锁住：DrawBackdropElement.equals 比的是 lambda 引用，
    // 每次重组新建 lambda ⇒ 每次都判不等 ⇒ 绘制缓存全废（滚动会掉帧）。
    val effects: BackdropEffectScope.() -> Unit = remember(refract, frost, depth, refractAmount, chromatic, vibrancy) {
        {
            // ★vibrancy 放最前：先提饱和度，再做折射/模糊，色彩不会被后续效果冲淡
            if (vibrancy) vibrancy()
            // ★先 lens 再 blur：
            //   lens 会把 padding 设成折射高度（采样时要多取一圈），
            //   blur 之后只在这个外扩范围内生效，边缘不会糊出锯齿。
            // ★lens 必须包 try：AGSL 是设备现编的，编不过就永久降级成纯模糊（见 lensBroken）
            if (refract > 0f && LiquidGlass.lensUsable()) {
                try {
                    val h = refract.dp.toPx()
                    // depth 模式：折射带至少要盖住一半高度，整块才会一起弯。
                    // 底栏 60dp 高、refract 传 26dp 就是"从上到下都在折射"。
                    val band = if (depth) {
                        maxOf(h, size.height * 0.5f)
                    } else h
                    // ★位移量：传了 refractAmount 就用它（胶囊走官方 0.71 比例），
                    //   没传就走原来的自动公式。
                    val amount = if (refractAmount >= 0f) {
                        refractAmount.dp.toPx()
                    } else {
                        band * (if (depth) 1.1f else 1.5f)
                    }
                    lens(
                        refractionHeight = band,
                        // ★折射量从 1.8 提到 2.8（2026-11-02「反射再多一点」）：
                        //   height 决定"边缘多宽在弯"，amount 决定"弯多狠"。
                        //   只加 height 会变成一圈模糊的过渡带；加 amount 才是真的把景往边上拽。
                        // ★系数随高度联动：refract 提到 22dp 后，2.8 倍位移≈62dp，
                        //   画面会被扯成万花筒；降到 1.5 倍≈33dp，弯得明显但不失真。
                        refractionAmount = amount,
                        depthEffect = depth,
                        chromaticAberration = chromatic
                    )
                } catch (t: Throwable) {
                    LiquidGlass.markLensBroken()
                }
            }
            // ★2026-11-02 第三次调：基数从 3dp 降到 1dp。
            //   用户连着三轮说"太模糊"—— 底栏是薄玻璃，模糊超过 ~2dp 就成雾了。
            //   现在 frost 只负责"加一点毛感"，真正的玻璃质感交给折射和边缘。
            // ★blur 也必须包 try：真机上 RenderEffect 的创建同样可能抛
            //   （个别 OEM 的驱动/SDK 组合），在 draw 阶段抛出来就是闪退。
            // ★frost <= 0 时**完全不调 blur**（2026-12-04）：原来最低也糊 1dp，
            //   那时候胶囊采样的是页面，1dp 看不出来；现在胶囊采样的是「镜像图标 +
            //   文字」，1.65dp 的模糊直接把 11sp 的字化成色块。要清晰就真的别糊。
            if (frost > 0f) {
                try {
                    // ★半径封顶 10dp：弹窗 frost 0.8 原本算到 11.4dp，
                    //   大半径 RenderEffect 在真机上很吃 GPU，也是弹窗崩溃的嫌疑之一
                    val r = (1f + frost * 13f).coerceAtMost(10f)
                    blur(radius = r.dp.toPx())
                } catch (t: Throwable) {
                    // 没有模糊就只是少了点毛感，玻璃本体还在
                }
            }
        }
    }

    val highlightProvider = remember(topHighlight, edgeWidth) {
        when {
            !topHighlight -> NoHighlightProvider
            // 默认宽度直接用共享实例，避免每次重组造新 lambda 打掉绘制缓存
            edgeWidth == 0.7f -> DefaultHighlightProvider
            else -> {
                // ★宽度变了要新造一个：Highlight 是不可变 data class，
                //   remember 的 key 里带上 edgeWidth 才不会读到旧值。
                //   intensity/falloff 跟默认保持一致 —— 只改粗细，不改亮度。
                val provider: () -> Highlight? = {
                    Highlight(
                        width = edgeWidth.dp,
                        alpha = 1f,
                        style = com.kyant.backdrop.highlight.HighlightStyle.Default(
                            // ★backdrop 2.0.2：intensity 改成 color 的 alpha，亮度语义不变
                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.48f),
                            angle = 45f,
                            falloff = 0.95f
                        )
                    )
                }
                provider
            }
        }
    }

    this
        // ★同 chip：缩放层常驻，只改参数，避免链长度变化引起离屏层残影
        .graphicsLayer {
            val s = if (pressed) 0.985f else 1f
            scaleX = s
            scaleY = s
        }
        // ★★★这里**不要**再套 Modifier.clip(shape)（2026-11-02 第六次修闪退，这次是弹窗）
        //   弹窗的玻璃本来就已经有两层离屏：drawBackdrop 自己的 placeWithLayer(Offscreen)
        //   + exportedBackdrop 的 recordLayer。我再加 .clip() 就是**第三层**，
        //   叠上 frost 0.8 时 11dp 的大半径 blur RenderEffect，真机 GPU 直接崩。
        //   表现就是：点任何带弹窗的选项 → 弹窗还没显示出来 → 闪退。
        //   库自己的 placeWithLayer 已经按 shape 裁过了，这层 clip 从头到尾是多余的。
        .drawBackdrop(
        backdrop = bd,
        shape = shapeProvider,
        effects = effects,
        highlight = highlightProvider,
        shadow = if (showShadow) DefaultShadowProvider else NoShadowProvider,
        // ★innerShadow 也关掉：它走「独立 GraphicsLayer + 自绘 outline」，
        //   是又一层离屏。厚度感交给 onDrawSurface 里自绘的内壁反光。
        innerShadow = null,
        exportedBackdrop = exported,
        layerBlock = layerBlock,
        onDrawSurface = {
            // ★玻璃自身的膜：浅色压白，深色压深蓝黑。
            //   iOS 26 的浮层玻璃中心接近清透，存在感来自折射和边缘，不是白雾；
            //   但内容容器（卡片）反过来 —— 正文直接读，必须靠这层膜顶住。
            drawRect(
                color = if (isDark) Color(0xFF0B1220).copy(alpha = veil)
                else Color.White.copy(alpha = veil)
            )
            // 强调色浸润：薄薄一层，让玻璃带一点冷调
            if (tintAlpha > 0f) {
                drawRect(color = tint.copy(alpha = tintAlpha * 0.55f))
            }
            // 按下的整体提亮（剩下的交给 layerBlock 的轻微缩放）
            if (pressed) {
                drawRect(color = Color.White.copy(alpha = if (isDark) 0.05f else 0.10f))
            }

            // ══ 内壁反光（2026-11-02「反射再多一点」）══════════════
            //   真实玻璃除了外沿的镜面高光，还有一圈**从边缘往内衰减**的亮度：
            //   光在玻璃内部反复反射，贴着侧壁最亮。只靠库的 Highlight（贴外沿一圈）
            //   会显得单薄，这一层补上"厚度"。
            //   用 5dp 宽的描边做出"外亮 → 中空 → 底部微亮"的三段渐变，
            //   光从上方来，所以顶部最亮、底部留一点地面反射。
            val cr = androidx.compose.ui.geometry.CornerRadius(corner.dp.toPx(), corner.dp.toPx())
            if (innerRim) {
            // ★顶部要比底部亮一档（用户问「上顶边为什么没有反射」）：
            //   光从上方来，玻璃的上沿是**整条漫反射带**，下沿只有地面反光。
            //   之前顶 0.20 / 底 0.13 差得太小，加上 Highlight 的加法混合把顶部冲白，
            //   看起来就像"只有下边有光"。现在顶部拉到 0.30，差距才看得出来。
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0.00f to Color.White.copy(alpha = if (isDark) 0.18f else 0.30f),
                    0.22f to Color.White.copy(alpha = if (isDark) 0.05f else 0.09f),
                    0.72f to Color.White.copy(alpha = if (isDark) 0.015f else 0.025f),
                    1.00f to Color.White.copy(alpha = if (isDark) 0.07f else 0.11f)
                ),
                cornerRadius = cr,
                // ★1.5dp：一条边就够，粗了就成白环
                style = Stroke(width = 1.5.dp.toPx())
            )
            // 最贴边的一条细亮线：玻璃的"切口"。1dp + 顶亮底弱，够定形就行
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = if (isDark) 0.30f else 0.52f),
                    0.5f to Color.White.copy(alpha = if (isDark) 0.05f else 0.09f),
                    1.0f to Color.White.copy(alpha = if (isDark) 0.12f else 0.20f)
                ),
                cornerRadius = cr,
                style = Stroke(width = 1.dp.toPx())
            )
            } // if (innerRim)
        }
    )
}

/**
 * ★★自绘玻璃条（**底栏专用，无离屏层**）—— 2026-11-02
 *
 * 为什么底栏也放弃 backdrop 库：
 *   指示块改自绘之后方块**还在**，这就锁定了唯一剩下的离屏层 —— 底栏本体自己。
 *   `drawBackdrop` 每条玻璃都要 createGraphicsLayer + 离屏录制；底栏是常驻节点，
 *   tab 切换/按下提亮都会让这层重录，旧位图清不干净就是那个方块。
 *   底栏是整屏最显眼的一块，宁可不要真实折射，也不能带方块。
 *
 * 代价与取舍：底栏不折射背后的内容了。但用户要的是"反射"，不是"折射" ——
 *   反射（高光、亮带、边缘光）完全可以自己画，而且画得比 shader 更可控。
 *   **弹窗仍然走真折射**（它不移动、不常驻重绘，且需要真模糊压住正文）。
 *
 * 光的三层（从上到下）：
 *   ① 顶部漫反射带 —— 光从上方来，上沿整条是亮的
 *   ② 中间镜面高光 —— 一条横向柔和亮带，这是"玻璃有弧面"的暗示（用户第 3 点要的）
 *   ③ 底部地面反光 —— 很淡，托住下沿
 */
