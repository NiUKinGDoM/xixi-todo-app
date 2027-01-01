package com.xixi.todo.nativeapp

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xixi.todo.nativeapp.ui.liquid.LiquidGlass
import com.xixi.todo.nativeapp.ui.TodoApp
import com.xixi.todo.nativeapp.ui.theme.ThemePrefs
import com.xixi.todo.nativeapp.ui.theme.XiXiTheme

class MainActivity : ComponentActivity() {
    private var themeMode by mutableStateOf("system")
    private var lastWidgetEdits = com.xixi.todo.nativeapp.ui.WidgetRoute.externalEdits.get()

    // Android 13+ 通知权限：首次进应用弹一次，用户拒绝也不反复打扰
    private val notifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        com.xixi.todo.nativeapp.data.ReminderScheduler.ensureChannel(this)
        if (!granted) {
            com.xixi.todo.nativeapp.ui.AppToast.show("未授权通知，到点不会提醒")
        }
    }

    /**
     * 设置页「开启通知权限」入口。
     * ★2026-12-11：原来只弹系统权限框 —— 用户拒绝过一次后 Android 不再弹，
     *   这个按钮就彻底失效（用户以为没这个权限）。现在分两种：
     *   · 首次/还能弹 → 弹系统权限框
     *   · 已拒绝或跳转系统设置页（小米/vivo 还要在那开横幅/悬浮通知）
     */
    fun requestNotifPermission() {
        val scheduler = com.xixi.todo.nativeapp.data.ReminderScheduler
        if (scheduler.areEnabled(this)) {
            com.xixi.todo.nativeapp.ui.AppToast.show("通知已开启，到点会弹顶部横幅")
            return
        }
        // 渠道被关（系统级开关还开着）→ 只能去设置页手动开
        if (scheduler.hasPermission(this) && !scheduler.channelEnabled(this)) {
            openNotificationSettings()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val asked = getSharedPreferences("xixi_todo_prefs", MODE_PRIVATE)
                .getBoolean("notif_permission_asked", false)
            val canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            if (!asked || canAskAgain) {
                getSharedPreferences("xixi_todo_prefs", MODE_PRIVATE)
                    .edit().putBoolean("notif_permission_asked", true).apply()
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                // 用户选过「拒绝且不再询问」→ 系统框弹不出来，只能去设置页
                openNotificationSettings()
            }
        } else {
            openNotificationSettings()
        }
    }

    /**
     * ★2026-12-11 自启动/电池优化白名单入口。
     * 先尝试标准「忽略电池优化」弹窗；国产 ROM 通常接不住或跳到自己的省电页，
     * 兜底跳应用详情，让用户手动开「允许自启动 / 不限制后台」。
     */
    fun requestBatteryWhitelist() {
        val scheduler = com.xixi.todo.nativeapp.data.ReminderScheduler
        if (scheduler.isIgnoringBatteryOptimizations(this)) {
            com.xixi.todo.nativeapp.ui.AppToast.show("已加入电池优化白名单，提醒不会被冻结")
            return
        }
        val intent = scheduler.batteryOptimizationIntent(this) ?: scheduler.appDetailsIntent(this)
        try {
            if (intent != null) startActivity(intent)
        } catch (t: Throwable) {
            val fallback = scheduler.appDetailsIntent(this)
            if (fallback != null) {
                try { startActivity(fallback) } catch (ignored: Throwable) {
                    com.xixi.todo.nativeapp.ui.AppToast.show("请到系统设置里给本 App 开启自启动")
                }
            }
        }
    }

    private fun openNotificationSettings() {
        val intent = com.xixi.todo.nativeapp.data.ReminderScheduler.notificationSettingsIntent(this)
        if (intent != null) {
            try { startActivity(intent); return } catch (ignored: Throwable) {}
        }
        // 兜底：跳应用详情
        try {
            startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (t: Throwable) {
            com.xixi.todo.nativeapp.ui.AppToast.show("打不开系统设置，请手动到设置里允许通知")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        LiquidGlass.init(this)
        // ★注入全局 Context：SafeTap.tap(null) 的震动与 SafeTap.run 的异常兜底提示
        //   依赖它，之前从未赋值 ⇒ 底栏长按/过格震动与异常提示全部静默失效
        com.xixi.todo.nativeapp.ui.SafeTap.appContext = applicationContext
        com.xixi.todo.nativeapp.data.ReminderScheduler.ensureChannel(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !com.xixi.todo.nativeapp.data.ReminderScheduler.hasPermission(this)
        ) {
            val asked = getSharedPreferences("xixi_todo_prefs", MODE_PRIVATE)
                .getBoolean("notif_permission_asked", false)
            if (!asked) {
                getSharedPreferences("xixi_todo_prefs", MODE_PRIVATE)
                    .edit().putBoolean("notif_permission_asked", true).apply()
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        themeMode = ThemePrefs.load(this)
        handleShortcutIntent(intent)
        // 启动/换肤后刷新一次桌面小部件
        com.xixi.todo.nativeapp.ui.WidgetUpdater.refreshAll(this)
        setContent {
            val systemDark = isSystemInDarkTheme()
            val dark = ThemePrefs.resolve(themeMode, systemDark)
            XiXiTheme(darkTheme = dark) {
                TodoApp(
                    isDark = dark,
                    onToggleTheme = {
                        val next = if (dark) "light" else "dark"
                        themeMode = next
                        ThemePrefs.save(this@MainActivity, next)
                    },
                    onNotifyPermission = { this@MainActivity.requestNotifPermission() },
                    // ★2026-12-11 设置页三档主题：跟随系统 / 浅色 / 深色
                    onThemeMode = { mode ->
                        themeMode = mode
                        ThemePrefs.save(this@MainActivity, mode)
                    },
                    onBatteryWhitelist = { this@MainActivity.requestBatteryWhitelist() }
                )
            }
        }
    }

    /** 回到前台时重读主题偏好：跟随系统模式下，用户从系统设置改了深浅能立刻生效。 */
    override fun onResume() {
        super.onResume()
        val saved = ThemePrefs.load(this)
        if (saved != themeMode) themeMode = saved
        // 小部件在后台改过数据 → 通知主界面回读磁盘
        val nowEdits = com.xixi.todo.nativeapp.ui.WidgetRoute.externalEdits.get()
        if (nowEdits != lastWidgetEdits) {
            lastWidgetEdits = nowEdits
            com.xixi.todo.nativeapp.ui.ShortcutRoute.externalRefreshRequests++
        }
        com.xixi.todo.nativeapp.ui.WidgetUpdater.refreshAll(this)
    }

    /** 桌面长按快捷方式「新建待办」与小部件跳转：冷启动与复用实例（singleTop）都从这里进 */
    private fun handleShortcutIntent(intent: Intent?) {
        if (intent?.action == "com.xixi.todo.nativeapp.action.NEW_TODO") {
            com.xixi.todo.nativeapp.ui.ShortcutRoute.newTodoRequests++
            // 清掉 action，避免切回前台再次触发
            intent.action = null
        } else if (intent?.action == "com.xixi.todo.nativeapp.widget.OPEN") {
            val id = intent.getStringExtra("todo_id") ?: ""
            if (id.isNotBlank()) {
                com.xixi.todo.nativeapp.ui.ShortcutRoute.openTodoId = id
                com.xixi.todo.nativeapp.ui.ShortcutRoute.openTodoRequests++
            }
            intent.action = null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
    }

    /**
     * ★2026-12-10 退出/切后台前把 2 秒防抖内还没推的改动补推上去（对齐桌面 flush_sync）。
     * 不依赖 Compose 的 pushJob（进程被杀协程就没了），直接从磁盘读最新数据推一次，幂等。
     * 后台线程 + 限时等 5 秒：网络不通也不能卡住退出。
     */
    override fun onStop() {
        super.onStop()
        // ★后台线程跑，绝不在主线程 join —— onStop 是主线程回调，
        //   join(5s) 会直接 ANR。进程通常在 onStop 后还会存活几秒，够网络请求完成；
        //   真被立刻杀掉也没关系：下次启动靠时间戳反推，数据不会丢。
        try {
            Thread({
                try { com.xixi.todo.nativeapp.data.TodoSync.flushOnExit(this) }
                catch (ignored: Throwable) {}
            }, "sync-flush-on-exit").start()
        } catch (ignored: Throwable) {}
    }
}
