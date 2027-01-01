package com.xixi.todo.nativeapp.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

import com.xixi.todo.nativeapp.data.Prefs
import com.xixi.todo.nativeapp.data.Categories
import com.xixi.todo.nativeapp.data.CategoryDef
import com.xixi.todo.nativeapp.data.Todo
import com.xixi.todo.nativeapp.data.TodoStore
import com.xixi.todo.nativeapp.data.TodoSync
import com.xixi.todo.nativeapp.data.advanceRepeat
import com.xixi.todo.nativeapp.ui.liquid.LiquidBackdropHost
import com.xixi.todo.nativeapp.ui.liquid.LiquidGlass
import com.xixi.todo.nativeapp.ui.liquid.LocalContentBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import com.xixi.todo.nativeapp.ui.liquid.LocalLiquidBackdrop
import com.xixi.todo.nativeapp.ui.theme.InkSecondary
import com.xixi.todo.nativeapp.ui.theme.LocalIsDark
import com.xixi.todo.nativeapp.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// 底栏 4 项：全部 / 未完成 / 已逾期 / 完成（跟桌面版五档里的四档对齐，去掉「今天」）
val FILTERS = listOf(
    "全部" to "all", "未完成" to "pending", "已逾期" to "overdue", "完成" to "done"
)

/**
 * 应用根布局 —— 1:1 对齐徒步小记验证过 143 版的骨架：
 *
 *   Box
 *   └─ LiquidBackdropHost（背景 + 全部内容，作为唯一采样源）
 *        └─ Box
 *             ├─ Canvas 画渐变背景（spots=false）
 *             ├─ AuroraLayer 流动光斑
 *             └─ MainContent
 *   ├─ TopBar（浮层，兄弟节点）
 *   ├─ BottomBar（浮层，兄弟节点）
 *   └─ AppToastHost
 *
 * ★背景必须在 LiquidBackdropHost **里面**：放外面玻璃采样到的是空纹理，
 *  折射出来一片死白 —— 这是上一版"整页都乱"的根因。
 * ★内容不给顶栏/底栏留固定 padding：浮层本来就盖在内容上，两边都留会白出一大截。
 */
@Composable
fun TodoApp(
    isDark: Boolean = LocalIsDark.current,
    onToggleTheme: () -> Unit = {},
    onNotifyPermission: () -> Unit = {},
    onThemeMode: (String) -> Unit = {},
    onBatteryWhitelist: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val hapticView = LocalView.current

    // 背景基准形态喂给 bgBackdrop（页面内卡片采样它，不会自采样）
    val bgBackdrop = rememberCanvasBackdrop(onDraw = { drawTodoBackground(isDark) })
    val contentBackdrop = rememberLayerBackdrop()
    // Miuix（prism_ui / FlSpeak 同源）内容层采样源：与 Kyant 宿主录同一棵子树，
    // 供新底栏做 prism_ui 的真实折射与色散
    val miuixContentBackdrop = top.yukonga.miuix.kmp.blur.rememberLayerBackdrop()

    val todos = remember { mutableStateListOf<Todo>() }
    // ★2026-12-11 读写盘共用一把锁：refreshData（双击底栏）和 persist 都走它，
    //   否则双击时正好赶上 persist 落盘，会读到半个文件/旧文件把内存刷回去。
    val saveMutex = remember { Mutex() }
    // ★默认落在「未完成」页：打开就能看到要做的全部事项
    var filter by remember { mutableStateOf("pending") }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var editing by remember { mutableStateOf<Todo?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    // 删除撤销：不弹确认框，删完立刻在底部弹 5 秒小条，可一键恢复（含原索引）
    var undoBatch by remember { mutableStateOf<List<Pair<Int, Todo>>?>(null) }
    var undoLabel by remember { mutableStateOf("") }
    var undoSeconds by remember { mutableIntStateOf(5) }
    val undoScope = rememberCoroutineScope()
    var undoJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var showGuide by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var detailTodo by remember { mutableStateOf<Todo?>(null) }   // 点卡片看详情（只读）
    var multiSelect by remember { mutableStateOf(false) }        // 多选模式
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showUpdate by remember { mutableStateOf<com.xixi.todo.nativeapp.data.UpdateChecker.Release?>(null) }
    var showSyncConflict by remember { mutableStateOf(false) }   // 双端同时修改，等待用户选择
    // ★照徒步小记：下载状态用应用级 StateFlow，关弹窗/切页面仍在跑
    val dlState by com.xixi.todo.nativeapp.data.ApkDownloader.state.collectAsState()
    val updatePercent = when (val st = dlState) {
        is com.xixi.todo.nativeapp.data.ApkDownloader.State.Downloading ->
            if (st.total > 0) (st.done * 100 / st.total).toInt() else 0
        is com.xixi.todo.nativeapp.data.ApkDownloader.State.Installing,
        is com.xixi.todo.nativeapp.data.ApkDownloader.State.Ready -> 100
        else -> -1
    }
    val updateStatus = when (val st = dlState) {
        is com.xixi.todo.nativeapp.data.ApkDownloader.State.Downloading ->
            if (st.total > 0) "正在下载 ${st.done / 1024 / 1024}/${st.total / 1024 / 1024} MB"
            else "正在下载 ${st.done / 1024 / 1024} MB"
        is com.xixi.todo.nativeapp.data.ApkDownloader.State.Installing -> "正在安装…"
        is com.xixi.todo.nativeapp.data.ApkDownloader.State.Ready -> "已下载，可安装"
        is com.xixi.todo.nativeapp.data.ApkDownloader.State.Failed -> st.reason
        else -> ""
    }
    var showChangelog by remember { mutableStateOf(false) }
    // 二次退出：2 秒内再按一次返回键才真退出
    var exitArmed by remember { mutableStateOf(false) }
    // 顶栏标题：SharedPreferences 记住，默认「xixiの待办」
    val titlePrefs = ctx.getSharedPreferences("xixi_todo_prefs", android.content.Context.MODE_PRIVATE)
    var appTitle by remember {
        mutableStateOf(titlePrefs.getString("app_title", "xixiの待办") ?: "xixiの待办")
    }
    // ★2026-12-24 卡片视图：设置中独立开关，关闭时完整保留原 Liquid 界面与四段底栏
    var cardViewOn by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_CARD_VIEW, false)) }
    var vanishOn by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_VANISH, true)) }
    // ★2026-12-30 添加钮与底栏并排、按拇指热区左右换边（自动开关 + 锁定侧开关）
    var addAutoSide by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_ADD_AUTO_SIDE, true)) }
    var addLockLeft by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_ADD_LOCK_LEFT, false)) }
    var autoAddSide by remember { mutableStateOf(Prefs.getString(ctx, Prefs.KEY_ADD_SIDE_AUTO, "right")) }
    val addOnLeft = if (addAutoSide) autoAddSide == "left" else addLockLeft
    val handDetectedRef = rememberUpdatedState { detected: String ->
        if (Prefs.getBool(ctx, Prefs.KEY_ADD_AUTO_SIDE, true) &&
            Prefs.getString(ctx, Prefs.KEY_ADD_SIDE_AUTO, "right") != detected) {
            autoAddSide = detected
            Prefs.setString(ctx, Prefs.KEY_ADD_SIDE_AUTO, detected)
        }
    }
    var cardTab by remember { mutableStateOf("star") }
    // 每次点底栏按钮自增，通知卡片视图重置该页下钻状态（分类筛选 / 计划周月年）
    var cardResetTick by remember { mutableIntStateOf(0) }
    val cardLazyState = androidx.compose.foundation.lazy.rememberLazyListState()
    // ★滚动期间或弹窗打开时冻结极光动画：避免 contentBackdrop 每帧重录导致
    //   顶栏模糊/底栏折射重算，设置页等弹窗内滚动也不再被背景动画拖累。
    val scrolling by remember {
        androidx.compose.runtime.derivedStateOf {
            listState.isScrollInProgress || cardLazyState.isScrollInProgress ||
                OverlayOpen.count.intValue > 0
        }
    }
    var categoryOn by remember { mutableStateOf(Prefs.getBool(ctx, Prefs.KEY_CATEGORY_ON, true)) }
    var categories by remember { mutableStateOf(Categories.load(ctx)) }
    var showCategoryManager by remember { mutableStateOf(false) }
    var pendingAddCategory by remember { mutableStateOf("") }
    var pendingAddDue by remember { mutableStateOf("") }
    // ★添加分项时临时记住归属的大项（从详情弹窗的「＋ 添加分项」进入）
    var pendingAddParent by remember { mutableStateOf("") }
    var pendingAddParentTitle by remember { mutableStateOf("") }
    // ★桌面长按 App 图标「新建待办」快捷方式：MainActivity 收到 action 后自增请求号
    LaunchedEffect(ShortcutRoute.newTodoRequests) {
        if (ShortcutRoute.newTodoRequests > 0) {
            pendingAddCategory = ""
            pendingAddDue = ""
            showAdd = true
        }
    }
    // 主题深浅切换后小部件跟着换肤
    LaunchedEffect(isDark) { WidgetUpdater.refreshAll(ctx) }
    val scope = rememberCoroutineScope()
    val vanish = rememberVanishCoordinator(ctx, scope) { vanishOn }

    // ★切筛选页/双击底栏都回顶层：原来 LazyColumn 保留上一页滚动偏移，
    //   从「完成」切到「全部」还停在中下部，看着像没切换。
    /** 双击底栏：从磁盘重新读一次，保证看到的是最新数据 */
    fun refreshData() {
        scope.launch {
            val fresh = withContext(Dispatchers.IO) {
                saveMutex.withLock { TodoStore.load(ctx) }.also { loaded ->
                    com.xixi.todo.nativeapp.data.ReminderScheduler.reschedule(ctx, loaded)
                }
            }
            val freshIds = fresh.map { it.id }.toSet()
            todos.clear(); todos.addAll(fresh)
            // 清掉已不存在的选中项，避免多选计数出现幽灵 id
            selectedIds = selectedIds.intersect(freshIds)
            // 小部件外部改了数据时，正在显示的详情弹窗同步刷新，避免拿旧对象编辑覆盖新状态
            detailTodo = detailTodo?.let { old -> fresh.firstOrNull { it.id == old.id } }
            categories = Categories.load(ctx)
        }
    }

    // 从桌面小部件点条目进来：回读最新数据并打开该条详情
    LaunchedEffect(ShortcutRoute.openTodoRequests) {
        if (ShortcutRoute.openTodoRequests > 0) {
            val id = ShortcutRoute.openTodoId
            ShortcutRoute.openTodoId = ""
            showSettings = false
            showAdd = false
            showCategoryManager = false
            refreshData()
            if (id.isNotBlank()) {
                val found = withContext(Dispatchers.IO) { TodoStore.load(ctx) }
                    .firstOrNull { it.id == id }
                if (found != null) detailTodo = found
            }
        }
    }
    // 小部件在 App 进程外勾选/同步了数据：MainActivity.onResume 检测到后自增，这里回读磁盘
    LaunchedEffect(ShortcutRoute.externalRefreshRequests) {
        if (ShortcutRoute.externalRefreshRequests > 0) refreshData()
    }

    fun scrollToTop(immediate: Boolean = false) {
        scope.launch {
            if (immediate) listState.scrollToItem(0)
            else listState.animateScrollToItem(0)
        }
    }

    // 应用内更新：照徒步小记 —— StateFlow 状态机 + 镜像串行 + 签名校验 + 自动安装
    fun startUpdate(u: com.xixi.todo.nativeapp.data.UpdateChecker.Release) {
        com.xixi.todo.nativeapp.data.ApkDownloader.start(ctx, u.apkUrl, u.tag)
    }
    fun installApk() {
        val st = dlState
        if (st is com.xixi.todo.nativeapp.data.ApkDownloader.State.Ready) {
            com.xixi.todo.nativeapp.data.ApkDownloader.installCached(ctx, st.version)
        }
    }

    // 备份导出/导入：系统文件选择器，不依赖 READ/WRITE_EXTERNAL_STORAGE 权限
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val ok = try {
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(TodoStore.serialize(todos.toList()).toByteArray(Charsets.UTF_8))
                    true
                } ?: false
            } catch (t: Throwable) { false }
            withContext(Dispatchers.Main) {
                AppToast.show(if (ok) "备份已导出" else "导出失败，请换一个位置")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val text = try {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                }
            } catch (t: Throwable) { null }
            val parsed = text?.let { TodoStore.parse(it) }
            if (parsed == null) {
                withContext(Dispatchers.Main) { AppToast.show("文件格式不对，没有恢复") }
                return@launch
            }
            // 覆盖前先备份当前数据（跟 WebDAV 覆盖前备份同一条规矩）
            TodoStore.backupBeforeOverwrite(ctx)
            val saved = TodoStore.save(ctx, parsed)
            val now = System.currentTimeMillis()
            if (saved) TodoStore.writeMeta(ctx, now)
            if (saved) {
                com.xixi.todo.nativeapp.data.ReminderScheduler.reschedule(ctx, parsed)
                // ★2026-12-10 导入/恢复的数据也要推上云：原来只写本地 meta，
                //   不退出 App 就永远不同步，另一端看不到恢复的数据。
                //   这里直接推（不能调 persist —— 局部函数不能前向引用）。
                val cfg = withContext(Dispatchers.IO) { TodoSync.load(ctx) }
                if (cfg.ready) {
                    val r = withContext(Dispatchers.IO) {
                        TodoSync.upload(ctx, TodoStore.serialize(parsed), now)
                    }
                    if (r.first) withContext(Dispatchers.IO) { TodoStore.markPushed(ctx, now) }
                }
                withContext(Dispatchers.Main) {
                    todos.clear(); todos.addAll(parsed)
                    AppToast.show("已恢复 ${parsed.size} 条待办")
                }
            } else {
                withContext(Dispatchers.Main) { AppToast.show("恢复失败，请检查存储空间") }
            }
        }
    }

    // 串行写：快速连点以前会多个协程同时 rename 同一个 tmp 文件，丢改动（saveMutex 见上方声明）
    var pushJob by remember { mutableStateOf<Job?>(null) }
    // 分类定义独立防抖推送：不与待办 pushJob 互相取消
    var categoryPushJob by remember { mutableStateOf<Job?>(null) }

    fun persist() {
        val snapshot = todos.toList()
        pushJob?.cancel()
        scope.launch {
            // 本地保存成功才写本地 meta，也才有资格推云端（对齐桌面 save_todos）
            val ok = withContext(Dispatchers.IO) {
                saveMutex.withLock { TodoStore.save(ctx, snapshot) }
            }
            if (!ok) {
                AppToast.show("保存失败！请检查存储空间")
                return@launch
            }
            val nowLocal = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                TodoStore.writeMeta(ctx, nowLocal)
                // 数据变了就重排提醒：新加到点的、改时间的、勾完成取消的都在这里生效
                com.xixi.todo.nativeapp.data.ReminderScheduler.reschedule(ctx, snapshot)
            }
            // 桌面小部件即时刷新（与本地文件同一份真源）
            WidgetUpdater.refreshAll(ctx)

            val cfg = withContext(Dispatchers.IO) { TodoSync.load(ctx) }
            if (cfg.ready) {
                pushJob = launch {
                    delay(2000)
                    val latest = withContext(Dispatchers.IO) { TodoStore.serialize(todos.toList()) }
                    // ★上传与写 meta 用同一个 now：对齐桌面 _do_push（push 成功才 write_meta(now)），
                    //  本地与云端时间戳一致，下次拉取才不会把新数据误判成旧的。
                    val now = System.currentTimeMillis()
                    // ★2026-12-10 对齐桌面 _do_push：记下上传前的本地 meta。
                    //   上传期间用户可能又改了数据（persist 写新 meta），若这时用旧的 now
                    //   覆盖，时间戳会回退 → 下次同步把新数据误判成旧的。只有 meta 没变才写。
                    val metaBefore = withContext(Dispatchers.IO) { TodoStore.readMeta(ctx) }
                    val r = withContext(Dispatchers.IO) { TodoSync.upload(ctx, latest, now) }
                    if (r.first) {
                        withContext(Dispatchers.IO) {
                            if (TodoStore.readMeta(ctx) == metaBefore) {
                                // 仅当期间没有新改动时更新同步基准，避免误判冲突
                                TodoSync.markSynced(ctx, now)
                            } else {
                                // pushedAt 记本次推送时刻：即使期间有新改动，这次推送确实完成了，
                                // 新改动会由下一次 persist 的 pushJob / 退出 flush 负责。
                                TodoStore.markPushed(ctx, now)
                            }
                        }
                    } else {
                        AppToast.show("云同步失败：${r.second}")
                    }
                }
            }
        }
    }

    /** 分类定义改动后防抖 2 秒同步到云端；与 todos.json 各自时间戳、互不覆盖。 */
    /** 删除并记下原位置，5 秒内可通过撤销小条恢复；不弹确认框 */
    fun applyDeleteTodos(ids: Set<String>) {
        if (ids.isEmpty()) return
        // 删大项时连带删其分项，避免留下找不到父项的孤儿
        val allIds = ids.toMutableSet()
        todos.filter { it.parentId in allIds }.forEach { allIds.add(it.id) }
        val removed = mutableListOf<Pair<Int, Todo>>()
        val it = todos.iterator()
        var idx = 0
        while (it.hasNext()) {
            val t = it.next()
            if (t.id in allIds) {
                removed.add(idx to t)
                it.remove()
            } else idx++
        }
        if (removed.isEmpty()) return
        persist()
        undoBatch = removed
        undoLabel = if (removed.size == 1)
            "已删除「${removed[0].second.title.take(12)}」"
        else "已删除 ${removed.size} 项"
        undoSeconds = 5
        undoJob?.cancel()
        undoJob = undoScope.launch {
            for (s in 5 downTo 1) {
                undoSeconds = s
                delay(1000)
            }
            undoBatch = null
        }
    }

    /** 删除入口：先播粒子消散，约 0.8 时提交删除并显示撤销条；关闭开关则立即删除 */
    fun deleteTodos(ids: Set<String>) {
        if (ids.isEmpty()) return
        // 父项已在本次删除集合中时，子项随父卡一起消散，不单独再播一层
        val roots = ids.filter { id -> todos.firstOrNull { it.id == id }?.parentId !in ids }
        vanish.vanishThen(roots, staggerMs = 65L) { applyDeleteTodos(ids) }
    }

    fun undoDelete() {
        val batch = undoBatch ?: return
        undoJob?.cancel()
        batch.sortedBy { it.first }.forEach { (i, t) ->
            vanish.reset(t.id)
            vanish.restoreWithFade(t.id) { todos.add(i.coerceAtMost(todos.size), t) }
        }
        undoBatch = null
        persist()
        AppToast.show("已恢复")
    }

    /** 长按拖拽排序：把当前视图顺序写进每条的 order，与桌面 app.js 的 order 字段互通 */
    fun reorderTodos(visibleIds: List<String>) {
        if (visibleIds.size < 2) return
        val inView = visibleIds.toSet()
        val rest = todos.filter { it.id !in inView }.map { it.id }
        val rank = (visibleIds + rest).mapIndexed { i, id -> id to i }.toMap()
        var changed = false
        for (i in todos.indices) {
            val t = todos[i]
            val o = rank[t.id] ?: continue
            if (t.order != o) {
                todos[i] = t.copy(order = o)
                changed = true
            }
        }
        if (changed) persist()
    }

    /** 卡片视图长按拖拽：把 moving 移到 target 的全局位置，只改内存，松手时由 commit 持久化 */
    fun moveTodoBefore(movingId: String, targetId: String) {
        if (movingId == targetId) return
        val orderIds = sortTodos(todos.toList()).map { it.id }.toMutableList()
        val from = orderIds.indexOf(movingId)
        val to = orderIds.indexOf(targetId)
        if (from < 0 || to < 0 || from == to) return
        orderIds.removeAt(from)
        orderIds.add(to.coerceIn(0, orderIds.size), movingId)
        val rank = orderIds.withIndex().associate { it.value to it.index }
        for (i in todos.indices) {
            val t = todos[i]
            val o = rank[t.id] ?: continue
            if (t.order != o) todos[i] = t.copy(order = o)
        }
    }

    fun persistCategories() {
        categoryPushJob?.cancel()
        scope.launch {
            val cfg = withContext(Dispatchers.IO) { TodoSync.load(ctx) }
            if (!cfg.ready) return@launch
            categoryPushJob = launch {
                delay(2000)
                val r = withContext(Dispatchers.IO) { TodoSync.syncCategoriesOnce(ctx) }
                if (!r.first) AppToast.show("分类云同步失败：${r.second}")
                else if (r.third) withContext(Dispatchers.Main) { categories = Categories.load(ctx) }
            }
        }
    }

    // 完成待办时的礼花喝彩触发计数（尊重系统「动画缩放=0」的减少动效设置）
    var confettiTrigger by remember { mutableStateOf(0L) }
    var confettiBig by remember { mutableStateOf(false) }
    fun celebrate(big: Boolean = false) {
        val scale = android.provider.Settings.Global.getFloat(
            ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        )
        if (scale > 0f) {
            confettiBig = big
            confettiTrigger = System.currentTimeMillis()
        }
    }

    /** 实际提交完成/恢复；大项完成或恢复时联动其分项（与桌面 toggle 一致） */
    fun applyToggleTodo(todo: Todo) {
        val i = todos.indexOfFirst { it.id == todo.id }
        if (i < 0) return
        val t = todos[i]
        if (t.parentId.isBlank()) {
            if (t.done) {
                todos[i] = t.copy(done = false, doneAt = null)
                for (j in todos.indices) {
                    val k = todos[j]
                    if (k.parentId == t.id && k.done) todos[j] = k.copy(done = false, doneAt = null)
                }
            } else {
                todos[i] = advanceRepeat(t)
                val nowT = System.currentTimeMillis()
                for (j in todos.indices) {
                    val k = todos[j]
                    if (k.parentId == t.id && !k.done) todos[j] = k.copy(done = true, doneAt = nowT)
                }
            }
        } else {
            todos[i] = if (t.done) t.copy(done = false, doneAt = null)
                        else t.copy(done = true, doneAt = System.currentTimeMillis())
        }
        persist()
    }

    /** 勾选/取消待办统一入口：大项先划掉→粒子消散→提交+喝彩；分项只划掉；取消完成淡入恢复 */
    fun toggleTodo(todo: Todo) {
        val i = todos.indexOfFirst { it.id == todo.id }
        if (i < 0) return
        val t = todos[i]
        when {
            t.parentId.isBlank() && !t.done ->
                vanish.completeThen(t.id) {
                    applyToggleTodo(t)
                    celebrate(big = t.repeat == "none")
                }
            t.done -> vanish.restoreWithFade(t.id) { applyToggleTodo(t) }
            else -> {
                // 分项勾选：只做标题划掉动画，不整卡消散
                applyToggleTodo(t)
                celebrate()
            }
        }
    }

    /** 兼容旧调用点 */
    fun toggleDone(todo: Todo) = toggleTodo(todo)

    /** 切换星标/置顶（卡片视图与原界面共用） */
    fun togglePin(todo: Todo) {
        val i = todos.indexOfFirst { it.id == todo.id }
        if (i >= 0) {
            val old = todos[i]
            val newPin = !old.pinned
            todos[i] = old.copy(pinned = newPin)
            persist()
            AppToast.show(if (newPin) "已置顶：${old.title.take(14)}" else "已取消置顶")
        }
    }

    LaunchedEffect(Unit) {
        val cfg = withContext(Dispatchers.IO) { TodoSync.load(ctx) }
        if (cfg.ready) {
            // 分类定义独立同步：谁新用谁，先落地再决定待办用哪份
            val catRes = withContext(Dispatchers.IO) { TodoSync.syncCategoriesOnce(ctx) }
            if (catRes.third) withContext(Dispatchers.Main) { categories = Categories.load(ctx) }
            val pull = withContext(Dispatchers.IO) { TodoSync.download(ctx) }
            val remote = pull.first
            if (remote != null) {
                val parsed = withContext(Dispatchers.IO) { TodoStore.parse(remote.content) }
                if (parsed != null) {
                    // ★决策与桌面版 app.py sync_pull 完全一致：
                    //   只有「云端有 meta(ts>0) 且 remote <= local 且本地文件在」才判本地新；
                    //   云端没 meta(ts=0) 时按云端新处理（桌面版同理），避免两端行为相反。
                    val localTs = withContext(Dispatchers.IO) { TodoStore.readMeta(ctx) }
                    val localFile = java.io.File(ctx.filesDir, TodoStore.FILE_NAME)
                    val localFileExists = localFile.exists()
                    // ★保护本地数据：本地有内容但没 meta（老版本升级/meta 丢失）时不能让
                    //   云端空数据无声覆盖，判本地新反推上云（与桌面 app.py 同一条保护）。
                    val localHasData = localFileExists && localFile.length() > 2
                    val localUnprotected = localTs == 0L && localHasData
                    // ★2026-12-10 对齐桌面版 sync_pull：两端时间戳相等 = 已经同步过，
                    //   直接收工。原来只判 <=，相等时会被当成「本地新」白反推一遍云端，
                    //   每次开 App 都弹一次「本地更新，已推到云端」，同步状态也乱闪。
                    if (remote.updatedAt > 0L && remote.updatedAt == localTs && localFileExists) {
                        withContext(Dispatchers.Main) {
                            todos.clear(); todos.addAll(
                                withContext(Dispatchers.IO) { TodoStore.load(ctx) })
                            AppToast.show("已是最新")
                        }
                        return@LaunchedEffect
                    }
                    val localIsNewer = (remote.updatedAt > 0L && remote.updatedAt < localTs && localFileExists)
                        || localUnprotected
                    withContext(Dispatchers.IO) {
                        if (localIsNewer) {
                            // 本地更新 → 不覆盖，把本地反推上云，成功后写本地 meta（用 now）
                            val local = TodoStore.load(ctx)
                            val now = System.currentTimeMillis()
                            val r = TodoSync.upload(ctx, TodoStore.serialize(local), now)
                            if (r.first) TodoSync.markSynced(ctx, now)
                            withContext(Dispatchers.Main) {
                                todos.clear(); todos.addAll(local)
                                AppToast.show(if (r.first) "本地更新，已推到云端" else "反推失败：${r.second}")
                            }
                        } else {
                            // 云端新（或云端无 meta）→ 覆盖前先备份，再用云端，写 meta
                            //   （云端无 meta 时写 now，跟桌面版 remote_ts or now 一致）
                            val backup = TodoStore.backupBeforeOverwrite(ctx)
                            val saved = TodoStore.save(ctx, parsed)
                            if (saved) {
                                val syncedAt = if (remote.updatedAt > 0L) remote.updatedAt
                                               else System.currentTimeMillis()
                                TodoSync.markSynced(ctx, syncedAt)
                                WidgetUpdater.refreshAll(ctx)
                            }
                            withContext(Dispatchers.Main) {
                                if (saved) todos.clear(); todos.addAll(parsed)
                                AppToast.show(
                                    if (!saved) "写入本地失败"
                                    else "已从云端同步 ${parsed.size} 条" +
                                        (if (backup.isNotBlank()) "（已备份）" else "")
                                )
                            }
                        }
                    }
                    return@LaunchedEffect
                }
            }
        }
        val loaded = withContext(Dispatchers.IO) { TodoStore.load(ctx) }
        todos.clear(); todos.addAll(loaded)
        withContext(Dispatchers.IO) {
            com.xixi.todo.nativeapp.data.ReminderScheduler.reschedule(ctx, loaded)
        }
    }

    // ★2027-01-01 对齐电脑版 v1.9.5 同步节奏：20 秒轻量轮询只拉两个 meta，
    //   时间戳无变化就不下载整份待办/分类；双端同时修改时暂停覆盖并弹窗让用户选保留哪边。
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(20000)   // 让启动同步先跑完
        while (true) {
            kotlinx.coroutines.delay(20000)
            try {
                val cfg = withContext(Dispatchers.IO) { TodoSync.load(ctx) }
                if (!cfg.ready) continue
                if (pushJob?.isActive == true) continue
                // 正在添加/编辑/改分类或已有冲突弹窗时不打断
                if (editing != null || showAdd || showCategoryManager || showSyncConflict) continue
                val (remoteTodosTs, remoteCatTs) = withContext(Dispatchers.IO) { TodoSync.pollMeta(ctx) }
                if (remoteTodosTs < 0L || remoteCatTs < 0L) continue
                val localTs = withContext(Dispatchers.IO) { TodoStore.readMeta(ctx) }
                val localCatTs = withContext(Dispatchers.IO) { Categories.readMeta(ctx) }
                if (remoteCatTs != localCatTs) {
                    val catRes = withContext(Dispatchers.IO) { TodoSync.syncCategoriesOnce(ctx) }
                    if (catRes.third) withContext(Dispatchers.Main) { categories = Categories.load(ctx) }
                }
                if (remoteTodosTs <= 0L || remoteTodosTs <= localTs) continue
                val pushedAt = withContext(Dispatchers.IO) { TodoStore.readPushedAt(ctx) }
                if (localTs > pushedAt) continue
                // 云端更新且本地自上次同步后也改过 → 双端冲突，暂停自动覆盖
                if (withContext(Dispatchers.IO) { TodoSync.hasConflict(ctx, remoteTodosTs) }) {
                    withContext(Dispatchers.Main) { showSyncConflict = true }
                    continue
                }
                val pull = withContext(Dispatchers.IO) { TodoSync.download(ctx) }
                val remote = pull.first ?: continue
                val parsed = withContext(Dispatchers.IO) { TodoStore.parse(remote.content) }
                    ?: continue
                val applied = withContext(Dispatchers.IO) {
                    val backup = TodoStore.backupBeforeOverwrite(ctx)
                    val saved = TodoStore.save(ctx, parsed)
                    if (saved) {
                        TodoSync.markSynced(ctx, remote.updatedAt)
                        com.xixi.todo.nativeapp.data.ReminderScheduler.reschedule(ctx, parsed)
                        WidgetUpdater.refreshAll(ctx)
                    }
                    Pair(saved, backup.isNotBlank())
                }
                if (applied.first) {
                    withContext(Dispatchers.Main) {
                        todos.clear(); todos.addAll(parsed)
                        // 云端删掉的待办不能留在多选计数里（与 refreshData 同一条规矩）
                        selectedIds = selectedIds.intersect(parsed.map { it.id }.toSet())
                    }
                    android.util.Log.i("TodoApp", "轮询同步：已从云端更新 ${parsed.size} 条" +
                        if (applied.second) "（已备份）" else "")
                }
            } catch (t: Throwable) {
                android.util.Log.w("TodoApp", "轮询同步失败（不影响使用）", t)
            }
        }
    }

    // 首次打开引导弹窗：只弹一次，用 SharedPreferences 记住。列表里不再常驻引导卡。
    LaunchedEffect(Unit) {
        val prefs = ctx.getSharedPreferences("xixi_todo_prefs", android.content.Context.MODE_PRIVATE)
        if (!prefs.getBoolean("guide_shown", false)) {
            showGuide = true
            prefs.edit().putBoolean("guide_shown", true).apply()
        }
    }

    // 数据（含云端同步）落地后统一重排提醒。persist 内部已经排过，这里靠 snapshot 去重，
    // 但多排一次是幂等的（同请求码覆盖），代价可忽略。
    // ★key 用数据内容而不是 size：云端改了某条的 due/time 但条数不变时也要重排
    val todosRevision = todos.joinToString("|") { "${it.id}:${it.due}:${it.time}:${it.done}" }
    LaunchedEffect(todosRevision) {
        // ★2026-12-10 首帧 todos 是空的但磁盘有数据 = 还没加载完。此时重排会把已排好的
        //   提醒全部 cancel（离线打开尤其明显，闹钟直接全丢）。跳过这一帧，等数据加载后
        //   revision 变化再排。磁盘也空（首次安装）时排空列表无害，不跳过。
        if (todos.isEmpty() && withContext(Dispatchers.IO) { TodoStore.load(ctx).isNotEmpty() })
            return@LaunchedEffect
        withContext(Dispatchers.IO) {
            com.xixi.todo.nativeapp.data.ReminderScheduler.reschedule(ctx, todos.toList())
        }
    }

    // ★分项跟随大项缩进显示，不单独进主列表；卡片视图也只显示大项
    val visible = filterTodos(todos.filter { it.parentId.isBlank() }, filter)

    // ★切页回顶：必须在 filter 变化、列表重组完成后再滚，否则 scrollToItem(0)
    //   打在旧列表上（上一版就栽在这：点了没反应，得再双击一次）。
    LaunchedEffect(filter) {
        listState.scrollToItem(0)
    }

    // ★弹窗开关 / 视图切换 / 多选变化时，重置「再按一次退出」待命状态，
    //  避免「按一次返回 → 开个设置 → 关掉 → 再按一次直接退出」的误杀
    LaunchedEffect(OverlayOpen.count.intValue, cardViewOn, multiSelect) {
        exitArmed = false
    }
    // ★多级返回优先级：弹窗 > 多选 > 二次退出
    //   1) 有弹窗时由 GlassOverlay 自己的 BackHandler 关闭
    //   2) 多选模式返回 = 退出多选
    androidx.activity.compose.BackHandler(enabled = OverlayOpen.count.intValue == 0 && multiSelect) {
        multiSelect = false
        selectedIds = emptySet()
    }
    //   3) 二次返回退出 App：第一次提示「再按一次退出」，2 秒内第二次真正退出
    val backHapticView = androidx.compose.ui.platform.LocalView.current
    androidx.activity.compose.BackHandler(enabled = OverlayOpen.count.intValue == 0 && !multiSelect) {
        if (exitArmed) {
            (ctx as? android.app.Activity)?.finish()
        } else {
            exitArmed = true
            SafeTap.tap(backHapticView)
            AppToast.show("再按一次退出")
            scope.launch {
                kotlinx.coroutines.delay(2000)
                exitArmed = false
            }
        }
    }

    // ★更新检测：用户 2026-12-04 要求「进软件自动检测更新」→ 去掉 6 小时节流，
    //   每次启动都查。跳过版本（isSkipped）仍生效，不骚扰已选"跳过"的用户。
    LaunchedEffect(Unit) {
        delay(1500)   // 照徒步小记：让首屏先渲染完
        withContext(Dispatchers.IO) {
            when (val r = com.xixi.todo.nativeapp.data.UpdateChecker.check(ctx)) {
                is com.xixi.todo.nativeapp.data.UpdateChecker.Result.Update ->
                    withContext(Dispatchers.Main) { showUpdate = r.release }
                else -> Unit   // 已是最新/离线/失败都静默
            }
        }
    }

    // ★卡片视图回调稳定化：用 rememberUpdatedState + remember 固定引用，
    //  避免 TodoApp 每次重组都重建整棵卡片树（切页/切周月年卡顿的重组根因）
    val cardToggleRef = rememberUpdatedState({ t: Todo -> toggleDone(t) })
    val cardPinRef = rememberUpdatedState({ t: Todo -> togglePin(t) })
    val cardEditRef = rememberUpdatedState({ t: Todo -> editing = t })
    val cardDeleteRef = rememberUpdatedState({ t: Todo -> deleteTodos(setOf(t.id)) })
    val cardDetailRef = rememberUpdatedState({ t: Todo -> detailTodo = t })
    val cardToggleSelectRef = rememberUpdatedState({ id: String ->
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    })
    val cardEnterMultiRef = rememberUpdatedState({ id: String ->
        multiSelect = true
        selectedIds = setOf(id)
    })
    val cardCallbacks = remember {
        RowCallbacks(
            toggle = { cardToggleRef.value(it) },
            pin = { cardPinRef.value(it) },
            edit = { cardEditRef.value(it) },
            delete = { cardDeleteRef.value(it) },
            detail = { cardDetailRef.value(it) },
            toggleSelect = { cardToggleSelectRef.value(it) },
            enterMulti = { cardEnterMultiRef.value(it) }
        )
    }
    val cardExitMultiRef = rememberUpdatedState({
        multiSelect = false
        if (selectedIds.isNotEmpty()) selectedIds = emptySet()
    })
    val cardExitMulti = remember { { cardExitMultiRef.value() } }
    val cardAddRef = rememberUpdatedState({ cat: String?, due: String? ->
        pendingAddCategory = cat.orEmpty()
        pendingAddDue = due.orEmpty()
        showAdd = true
    })
    val cardAdd = remember { { c: String?, d: String? -> cardAddRef.value(c, d) } }
    val cardSelectTabRef = rememberUpdatedState({ key: String ->
        cardTab = key
        multiSelect = false
        if (selectedIds.isNotEmpty()) selectedIds = emptySet()
        if (cardLazyState.firstVisibleItemIndex > 0 || cardLazyState.firstVisibleItemScrollOffset > 0)
            scope.launch { cardLazyState.scrollToItem(0) }
    })
    val cardSelectTab = remember { { k: String -> cardSelectTabRef.value(k) } }

    CompositionLocalProvider(
        LocalLiquidBackdrop provides bgBackdrop,
        LocalContentBackdrop provides contentBackdrop,
        com.xixi.todo.nativeapp.ui.liquid.miuix.LocalMiuixContentBackdrop provides miuixContentBackdrop
    ) {
        Surface(color = if (isDark) Color(0xFF0B1220) else Color(0xFFF7F9FC)) {
            // ★★卡片视图与原界面共用同一个 LiquidBackdropHost + 背景 + 浮层架构：
            //   只换内容层布局与底栏菜单项，顶栏/底栏/悬浮钮/玻璃材质全部原样复用。
            Box(modifier = Modifier.fillMaxSize()) {
                // 弹窗打开时整层轻微模糊。
                // ★性能：原来用 animateFloatAsState 并在组合期读 bgBlur 决定要不要 blur，
                //   200ms 动画的每一帧都会重组整棵树（含全部卡片和底栏）。
                //   现在用 Animatable，在 graphicsLayer 的 layer 阶段读值 —— 只重绘这一层，
                //   零重组。弹窗开关是低频事件，LaunchedEffect 只在那时跑一次。
                val overlayCount by OverlayOpen.count
                val blurTarget = if (overlayCount > 0 && LiquidGlass.gpuEffectsUsable) 16f else 0f
                val blurAnim = remember { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(blurTarget) {
                    blurAnim.animateTo(blurTarget, tween(200))
                }

                // ★背景 + 内容 = 唯一采样源；浮层是它的兄弟
                LiquidBackdropHost(
                    state = contentBackdrop,
                    modifier = Modifier.fillMaxSize()
                        .layerBackdrop(miuixContentBackdrop)
                        .graphicsLayer {
                        val r = blurAnim.value
                        renderEffect = if (r > 0.05f) androidx.compose.ui.graphics.BlurEffect(
                            radiusX = r * density,
                            radiusY = r * density,
                            edgeTreatment = androidx.compose.ui.graphics.TileMode.Clamp
                        ) else null
                        // Modifier.blur 内部就是 Offscreen；这里显式声明保持合成行为一致
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    }
                ) {
                    Box(modifier = Modifier.fillMaxSize().observeHandBias { handDetectedRef.value(it) }) {
                        // 屏幕背景：不画光斑（交给下面会流动的 AuroraLayer，否则叠两层太亮）
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawTodoBackground(isDark, spots = false)
                        }
                        AuroraLayer(modifier = Modifier.fillMaxSize(), paused = scrolling)

                        if (cardViewOn) {
                            CardViewContent(
                                todos = todos.filter { it.parentId.isBlank() },
                                allTodos = todos,
                                categories = categories,
                                categoryOn = categoryOn,
                                tab = cardTab,
                                resetTick = cardResetTick,
                                cb = cardCallbacks,
                                scrollState = cardLazyState,
                                multiSelect = multiSelect,
                                selectedIds = selectedIds,
                                onExitMulti = cardExitMulti,
                                onAdd = cardAdd,
                                onSelectTab = cardSelectTab,
                                onMoveTodo = { a, b -> moveTodoBefore(a, b) },
                                onCommitReorder = { persist() },
                                vanish = vanish
                            )
                        } else {
                        MainContent(
                            listState = listState,
                            todos = visible,
                            allTodos = todos,
                            filter = filter,
                            onToggle = { todo ->
                                SafeTap.tap(hapticView)
                                toggleTodo(todo)
                            },
                            onPin = { todo ->
                                val i = todos.indexOfFirst { it.id == todo.id }
                                if (i >= 0) {
                                    val old = todos[i]
                                    val newPin = !old.pinned
                                    todos[i] = old.copy(pinned = newPin)
                                    persist()
                                    // ★与桌面 togglePin 一致：给明确反馈
                                    AppToast.show(if (newPin) "已置顶：${old.title.take(14)}" else "已取消置顶")
                                }
                            },
                            onEdit = { editing = it },
                            onDelete = { deleteTodos(setOf(it.id)) },
                            onDetail = { detailTodo = it },
                            onAdd = { showAdd = true },
                            onSettings = { showSettings = true },
                            multiSelect = multiSelect,
                            selectedIds = selectedIds,
                            onToggleSelect = { id ->
                                selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                            },
                            onEnterMulti = { id ->
                                multiSelect = true
                                selectedIds = setOf(id)
                            },
                            onReorder = { ids -> reorderTodos(ids) },
                            vanish = vanish
                        )
                        }
                    }
                }

                // ★浮层：顶栏、底栏都是采样源的兄弟节点，画在它之后
                //  卡片视图也支持长按进入多选，顶栏/底栏完全复用同一套
                if (multiSelect) {
                    MultiSelectBar(
                        selectedCount = selectedIds.size,
                        isDark = isDark,
                        onExit = { multiSelect = false; selectedIds = emptySet() },
                        onSelectAll = {
                            // 卡片视图按当前页可见范围全选（星标/计划=未完成，已完成=已完成）
                            val scopeList = when {
                                cardViewOn && cardTab == "done" -> todos.filter { it.done }
                                cardViewOn -> todos.filter { !it.done }
                                else -> visible
                            }
                            val scopeIds = scopeList.map { it.id }.toSet()
                            selectedIds = if (scopeIds.isNotEmpty() && selectedIds.containsAll(scopeIds))
                                emptySet() else scopeIds
                        },
                        onDone = {
                            // ★与单条勾选一致：重复任务要滚到下个周期，不能永久标完成
                            val commit = {
                                val n = selectedIds.size
                                todos.forEachIndexed { i, t ->
                                    if (t.id in selectedIds) {
                                        todos[i] = if (t.repeat != "none") advanceRepeat(t)
                                                   else t.copy(done = true, doneAt = System.currentTimeMillis())
                                    }
                                }
                                persist(); multiSelect = false; selectedIds = emptySet()
                                celebrate(big = true)
                                AppToast.show("已处理 $n 条")
                            }
                            val targetIds = todos.filter { it.id in selectedIds && !it.done }.map { it.id }
                            vanish.vanishThen(targetIds, staggerMs = 65L, onCommit = commit)
                        },
                        onPin = {
                            todos.forEachIndexed { i, t ->
                                if (t.id in selectedIds) todos[i] = t.copy(pinned = true)
                            }
                            persist(); multiSelect = false; selectedIds = emptySet()
                            AppToast.show("已置顶")
                        },
                        onDelete = {
                            val n = selectedIds.size
                            deleteTodos(selectedIds)
                            persist(); multiSelect = false; selectedIds = emptySet()
                            AppToast.show("已删除 $n 项")
                        },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                } else {
                    TopBar(
                        title = appTitle,
                        onEditTitle = { showRename = true },
                        isDark = isDark,
                        onToggleTheme = onToggleTheme,
                        onSettings = { showSettings = true },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
                com.xixi.todo.nativeapp.ui.liquid.miuix.MiuixGlassBottomBar(
                    dark = isDark,
                    selected = if (cardViewOn) cardTab else filter,
                    onSelect = { key ->
                        if (cardViewOn) {
                            // 点底栏按钮＝回到「本按钮页面」的最上层：重置该页下钻状态并回顶，
                            // 不再强制跳回默认栏「星标」
                            val sameTab = key == cardTab
                            cardTab = key
                            multiSelect = false
                            selectedIds = emptySet()
                            cardResetTick++
                            scope.launch { cardLazyState.animateScrollToItem(0) }
                            if (sameTab) {
                                refreshData()
                                AppToast.show("已回到本页顶部")
                            }
                        } else if (key == filter) {
                            // 双击当前页：回顶 + 重读数据
                            refreshData()
                            scope.launch { listState.animateScrollToItem(0) }
                            AppToast.show("已回到顶部")
                        } else {
                            filter = key   // 回顶由 LaunchedEffect(filter) 在新列表组合后执行
                        }
                    },
                    onAdd = { pendingAddCategory = ""; pendingAddDue = ""; showAdd = true },
                    onSettings = { showSettings = true },
                    addOnLeft = addOnLeft,
                    // 弹窗打开时添加钮保持可见（不再隐藏）
                    hideAddButton = false,
                    keys = if (cardViewOn) listOf("star", "plan", "done")
                           else listOf("all", "pending", "overdue", "done"),
                    labels = if (cardViewOn) listOf("星标", "计划", "已完成")
                             else listOf("全部", "未完成", "已逾期", "完成"),
                    icons = if (cardViewOn) listOf(TodoIcon.PIN, TodoIcon.TODAY, TodoIcon.DONE)
                            else listOf(TodoIcon.ALL, TodoIcon.PENDING, TodoIcon.OVERDUE, TodoIcon.DONE),
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
                // 删除撤销玻璃操作条：抬到添加按钮上方，不弹确认框，5 秒内一键恢复
                com.xixi.todo.nativeapp.ui.liquid.miuix.UndoGlassBanner(
                    visible = undoBatch != null,
                    text = undoLabel,
                    seconds = undoSeconds,
                    dark = isDark,
                    onUndo = { undoDelete() },
                    // ★添加钮与底栏并排后，撤销条浮在底栏上方 12dp，随添加钮左右镜像
                    modifier = Modifier
                        .align(if (addOnLeft) Alignment.BottomStart else Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .then(if (addOnLeft) Modifier.padding(start = 64.dp, bottom = 84.dp)
                              else Modifier.padding(end = 64.dp, bottom = 84.dp))
                )
                // 完成待办时的礼花喝彩：覆盖在浮层之上，不拦截点击
                ConfettiOverlay(
                    trigger = confettiTrigger, big = confettiBig, dark = isDark,
                    modifier = Modifier.fillMaxSize().zIndex(10f)
                )
            }
        }
    }

    // 双端同时修改：暂停自动覆盖，点空白/返回只关闭，不偷偷选任何一边
    if (showSyncConflict) {
        GlassOverlay(onDismiss = { showSyncConflict = false }) {
            Column {
                Text("同步冲突", color = com.xixi.todo.nativeapp.ui.theme.Ink,
                    fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("手机和电脑同时修改了待办，已暂停自动覆盖，两边数据都还在。请选择保留哪一边：",
                    color = InkSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(14.dp))
                GlassButton("保留手机并上传", onClick = {
                    showSyncConflict = false
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            val local = TodoStore.load(ctx)
                            val now = System.currentTimeMillis()
                            val up = TodoSync.upload(ctx, TodoStore.serialize(local), now)
                            if (up.first) TodoSync.markSynced(ctx, now)
                            up
                        }
                        AppToast.show(if (r.first) "已保留手机并上传" else "上传失败：${r.second}")
                    }
                }, modifier = Modifier.fillMaxWidth(), primary = true)
                Spacer(Modifier.height(8.dp))
                GlassButton("用云端覆盖手机", onClick = {
                    showSyncConflict = false
                    scope.launch {
                        val parsed = withContext(Dispatchers.IO) {
                            val down = TodoSync.download(ctx)
                            val list = down.first?.let { TodoStore.parse(it.content) }
                                ?: return@withContext null
                            TodoStore.backupBeforeOverwrite(ctx)
                            if (TodoStore.save(ctx, list)) {
                                TodoSync.markSynced(ctx, down.first!!.updatedAt)
                                com.xixi.todo.nativeapp.data.ReminderScheduler.reschedule(ctx, list)
                            }
                            list
                        }
                        if (parsed != null) {
                            todos.clear(); todos.addAll(parsed)
                            AppToast.show("已采用云端版本")
                        } else AppToast.show("拉取云端失败")
                    }
                }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                GlassButton("稍后处理", onClick = { showSyncConflict = false },
                    modifier = Modifier.fillMaxWidth())
            }
        }
    }

    if (showGuide) {
        FirstRunGuideDialog(onDismiss = { showGuide = false })
    }
    // 待办详情（含分项列表与「＋ 添加分项」入口）
    detailTodo?.let { todo ->
        val kids = todos.filter { it.parentId == todo.id }
        TodoDetailDialog(
            todo,
            onClose = { detailTodo = null },
            onEdit = { editing = it; detailTodo = null },
            onDelete = { deleteTodos(setOf(it.id)); detailTodo = null },
            subtasks = kids,
            onToggleSubtask = { k ->
                val i = todos.indexOfFirst { it.id == k.id }
                if (i >= 0) {
                    todos[i] = if (todos[i].done) todos[i].copy(done = false, doneAt = null)
                                else todos[i].copy(done = true, doneAt = System.currentTimeMillis())
                    persist()
                }
            },
            onAddSubtask = if (todo.done) null else ({
                pendingAddParent = todo.id
                pendingAddParentTitle = todo.title
                pendingAddCategory = todo.category
                pendingAddDue = todo.due
                detailTodo = null
                showAdd = true
            })
        )
    }
    // 更新提示
    showUpdate?.let { u ->
        UpdateDialog(
            version = u.tag, notes = u.body,
            percent = updatePercent, status = updateStatus,
            onDismiss = { showUpdate = null },
            onSkip = { showUpdate = null },   // 保留参数兼容；弹窗已去掉"跳过此版"
            onUpdate = { startUpdate(u) },
            onInstall = { installApk() },
            // ★照徒步小记：失败时"改用浏览器下载"—— 打开新仓库 Releases 页面
            onBrowser = { com.xixi.todo.nativeapp.data.UpdateChecker.openDownload(ctx) }
        )
    }
    if (showChangelog) {
        ChangelogDialog(onDismiss = { showChangelog = false })
    }
    if (showRename) {
        RenameTitleDialog(
            current = appTitle,
            onDismiss = { showRename = false },
            onSave = { newTitle ->
                appTitle = newTitle
                titlePrefs.edit().putString("app_title", newTitle).apply()
                WidgetUpdater.refreshAll(ctx)
                showRename = false
                AppToast.show("标题已更新")
            }
        )
    }
    if (showAdd) {
        AddDialog(
            onDismiss = {
                showAdd = false
                pendingAddParent = ""
                pendingAddParentTitle = ""
            },
            categoryOn = categoryOn,
            categories = categories,
            initialCategory = pendingAddCategory,
            initialDue = pendingAddDue,
            parentTitle = pendingAddParentTitle,
            parents = todos.filter { it.parentId.isBlank() && !it.done },
            initialParentId = pendingAddParent,
            intentParentId = pendingAddParent,
            // ★总任务输入完点「＋ 添加分项」：先建总任务，再切到该总任务的分项模式
            onAddWithSubtask = { title, priority, due, time, repeat, note, category ->
                val newId = "t" + System.currentTimeMillis().toString(36) +
                    (Math.random() * 1e6).toInt().toString()
                todos.add(0, Todo(
                    id = newId, title = title, priority = priority,
                    due = due, time = time, repeat = repeat, note = note,
                    category = if (categoryOn) category else "",
                    parentId = ""
                ))
                persist()
                pendingAddParent = newId
                pendingAddParentTitle = title
                pendingAddCategory = if (categoryOn) category else ""
                pendingAddDue = due
                AppToast.show("已建总任务，继续添加分项")
            },
            // ★分项模式连续添加：保存一条后弹窗保持打开，可继续添加下一条分项
            onAddSubtaskKeepOpen = { title ->
                val parent = todos.firstOrNull { it.id == pendingAddParent }
                if (parent != null) {
                    todos.add(0, Todo(
                        id = "t" + System.currentTimeMillis().toString(36) +
                            (Math.random() * 1e6).toInt().toString(),
                        title = title, priority = parent.priority,
                        due = parent.due, time = parent.time,
                        repeat = parent.repeat, note = "",
                        category = parent.category,
                        parentId = parent.id
                    ))
                    persist()
                    AppToast.show("已添加分项，可继续添加")
                }
            },
            onAdd = { title, priority, due, time, repeat, note, category, pickedParentId ->
                // 弹窗内选择的大项优先；未选时兼容从详情「添加分项」进入的预置归属
                val parentId = pickedParentId.ifBlank { pendingAddParent }
                todos.add(
                    0, Todo(
                        id = "t" + System.currentTimeMillis().toString(36) + (Math.random() * 1e6).toInt().toString(),
                        title = title, priority = priority,
                        due = due, time = time,
                        repeat = repeat, note = note,
                        category = if (categoryOn) category else "",
                        parentId = parentId
                    )
                )
                persist()
                showAdd = false
                pendingAddCategory = ""
                pendingAddDue = ""
                pendingAddParent = ""
                pendingAddParentTitle = ""
                AppToast.show(if (parentId.isNotBlank()) "已添加分项" else "已添加")
            }
        )
    }
    editing?.let { todo ->
        EditDialog(
            todo = todo,
            onDismiss = { editing = null },
            categoryOn = categoryOn,
            categories = categories,
            onSave = { changed ->
                val i = todos.indexOfFirst { it.id == changed.id }
                if (i >= 0) todos[i] = changed
                persist()
                editing = null
                AppToast.show("已保存")
            },
            onDelete = { deleteTodos(setOf(todo.id)); editing = null }
        )
    }
    if (showSettings) {
        SettingsDialog(
            ctx = ctx,
            onDismiss = { showSettings = false },
            onClearDone = {
                val n = todos.count { it.done }
                // ★与桌面一致：没有已完成就不动数据、只提示
                if (n == 0) {
                    AppToast.show("没有已完成的待办")
                } else {
                    deleteTodos(todos.filter { it.done }.map { it.id }.toSet())
                }
            },
            onAddAutoSide = { addAutoSide = it },
            onAddLockLeft = { addLockLeft = it },
            onVanish = { vanishOn = it },
            onReminderChanged = {
                com.xixi.todo.nativeapp.data.ReminderScheduler.reschedule(ctx, todos)
            },
            onSynced = { list, updatedAt ->
                // ★2026-12-11：手动下载会替换整份数据，先取消还在排队的 push，
                //   否则 2 秒后它把下载前的旧快照推上云，把刚下载的新数据冲掉。
                pushJob?.cancel()
                pushJob = null
                // 分类防抖推送也必须取消：否则手动下载后 2 秒会把旧分类反推上云
                categoryPushJob?.cancel()
                categoryPushJob = null
                todos.clear(); todos.addAll(list)
                categories = Categories.load(ctx)
                scope.launch(Dispatchers.IO) {
                    TodoStore.writeMeta(ctx, updatedAt)
                    // ★2026-12-11：手动下载后必须 markPushed，否则 updatedAt>pushedAt，
                    //   退出 flush 会误判「有未推改动」反推旧数据，轮询也永久跳过。
                    TodoStore.markPushed(ctx, updatedAt)
                }
                AppToast.show("已同步 ${list.size} 条")
            },
            onCheckUpdate = {
                // 手动检查：立即联网，不受 6 小时节流限制
                scope.launch {
                    AppToast.show("正在检查更新…")
                    val cur = com.xixi.todo.nativeapp.data.UpdateChecker.currentVersion()
                    when (val r = withContext(Dispatchers.IO) {
                        com.xixi.todo.nativeapp.data.UpdateChecker.check(ctx)
                    }) {
                        is com.xixi.todo.nativeapp.data.UpdateChecker.Result.Update -> {
                            showSettings = false
                            showUpdate = r.release
                        }
                        com.xixi.todo.nativeapp.data.UpdateChecker.Result.Offline ->
                            AppToast.show("离线，稍后再试")
                        com.xixi.todo.nativeapp.data.UpdateChecker.Result.UpToDate ->
                            AppToast.show("已是最新版本 v$cur")
                        com.xixi.todo.nativeapp.data.UpdateChecker.Result.Failed ->
                            AppToast.show("检查失败，请稍后再试")
                    }
                }
            },
            onChangelog = {
                showSettings = false
                showChangelog = true
            },
            onExportBackup = {
                val stamp = java.time.LocalDateTime.now().format(
                    java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
                exportLauncher.launch("xixi-todo-backup-$stamp.json")
            },
            onImportBackup = {
                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onNotifyPermission = onNotifyPermission,
            onThemeMode = onThemeMode,
            onBatteryWhitelist = onBatteryWhitelist,
            onCardView = {
                cardViewOn = it
                cardTab = "star"
                multiSelect = false; selectedIds = emptySet()
                scope.launch { cardLazyState.scrollToItem(0) }
            },
            onCategoryOn = { categoryOn = it },
            categories = categories,
            onOpenCategories = { showCategoryManager = true },
            onCategoriesSynced = { categories = Categories.load(ctx) }
        )
    }
    if (showCategoryManager) {
        CategoryManagerDialog(
            categories = categories,
            onSave = { next, old ->
                categories = next
                Categories.save(ctx, next)
                // 分类改名时把该分类下待办的 category 一起迁移，否则改名后待办会掉回收集箱
                val oldNames = old.map { it.name }.toSet()
                val nextNames = next.map { it.name }.toSet()
                val removed = oldNames - nextNames
                val added = nextNames - oldNames
                val rename = if (removed.size == 1 && added.size == 1)
                    mapOf(removed.first() to added.first()) else emptyMap()
                val valid = nextNames
                for (i in todos.indices) {
                    val cur = todos[i].category
                    if (cur.isBlank()) continue
                    val migrated = rename[cur] ?: cur
                    if (migrated != cur || migrated !in valid) {
                        // 删除的分类下待办归入第一项（category 置空，显示时落到首分类）
                        todos[i] = todos[i].copy(category = if (migrated in valid) migrated else "")
                    }
                }
                persist()
                persistCategories()
                AppToast.show("分类已保存")
            },
            onDismiss = { showCategoryManager = false }
        )
    }
    // ★Toast 必须在所有弹窗之后绘制（最上层）—— 原来挂在内容 Box 里，
    //   弹窗打开时 Toast 被盖住，"正在检查更新""已同步"等提示根本看不见。
    AppToastHost()
}

private fun filterTodos(list: List<Todo>, filter: String): List<Todo> {
    val today = java.time.LocalDate.now().toString()
    val out = when (filter) {
        "today" -> list.filter { !it.done && it.due == today }
        "pending" -> list.filter { !it.done }
        "overdue" -> list.filter { !it.done && isValidDate(it.due) && it.due < today }
        "done" -> list.filter { it.done }
        else -> list
    }
    return sortTodos(out)
}

/** ★排序与桌面 app.js sortTodos 完全一致，卡片视图与原列表共用：
 *   置顶 → 未完成 → 手动order → 优先级三档 → 有due在前 → 日期升序 → createdAt 降序 */
fun sortTodos(list: List<Todo>): List<Todo> {
    val prioOrder = mapOf("high" to 0, "medium" to 1, "low" to 2)
    return list.sortedWith(
        compareBy<Todo> { it.pinned.not() }          // 置顶在前
            .thenBy { it.done }                       // 未完成在前
            .thenBy { it.order ?: Int.MAX_VALUE }     // 手动拖拽顺序（无 order 排最后）
            .thenBy { prioOrder[it.priority] ?: 1 }   // 高→中→低（原来中低不分档）
            .thenBy { if (it.due.isBlank()) 1 else 0 }// 有截止日期在前
            .thenBy { it.due }                        // 日期升序
            .thenByDescending { it.createdAt }        // 创建时间新的在前
    )
}

/** 背景基准形态：一份画法两处用（屏幕 Canvas spots=false + bgBackdrop spots=true）。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTodoBackground(
    dark: Boolean,
    spots: Boolean = true
) {
    drawRect(
        brush = Brush.linearGradient(
            colors = if (dark) listOf(Color(0xFF0B1120), Color(0xFF101A2E), Color(0xFF16203A))
            else listOf(Color(0xFFF8F9FC), Color(0xFFFAFAFC), Color(0xFFF7F8FA)),
            start = Offset(0f, 0f), end = Offset(900f, 1600f)
        )
    )
    if (!spots) return

    fun spot(c: Color, d: Float, left: Float, top: Float) {
        val center = Offset(left + d / 2f, top + d / 2f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(0f to c, 0.68f to Color.Transparent),
                center = center, radius = d / 2f
            ),
            radius = d / 2f, center = center
        )
    }
    val w = size.width
    val h = size.height
    val d1 = w * 0.70f
    spot(if (dark) Color(0xFF6366F1).copy(0.26f) else Color(0xFF60A5FA).copy(0.10f), d1, -0.14f * w, -0.16f * h)
    val d2 = w * 0.60f
    spot(if (dark) Color(0xFFBE185D).copy(0.24f) else Color(0xFFE0E7FF).copy(0.10f), d2, w - d2 + 0.16f * w, h - d2 + 0.14f * h)
    val d3 = w * 0.54f
    spot(if (dark) Color(0xFF0F766E).copy(0.22f) else Color(0xFF2DD4BF).copy(0.08f), d3, 0.32f * w, -0.20f * h)
}

/** ★桌面长按 App 图标「新建待办」快捷方式与桌面小部件跳转：MainActivity 收到后自增，TodoApp 监听 */
object ShortcutRoute {
    var newTodoRequests by mutableStateOf(0)
    var openTodoRequests by mutableStateOf(0)
    var openTodoId = ""
    var externalRefreshRequests by mutableStateOf(0)
}
