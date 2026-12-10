package com.xixi.todo.nativeapp

import android.Manifest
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

    // Android 13+ 通知权限：首次进应用弹一次，用户拒绝也不反复打扰
    private val notifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        com.xixi.todo.nativeapp.data.ReminderScheduler.ensureChannel(this)
        if (!granted) {
            android.widget.Toast.makeText(this, "未授权通知，到点不会提醒", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** 设置页「开启通知权限」入口：用户首次拒绝后从这里恢复 */
    fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !com.xixi.todo.nativeapp.data.ReminderScheduler.hasPermission(this)
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        LiquidGlass.init(this)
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
                    onNotifyPermission = { this@MainActivity.requestNotifPermission() }
                )
            }
        }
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
