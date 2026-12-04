package com.xixi.todo.nativeapp.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 开机 / 跨天 / 时区变化时重排提醒。
 *
 * AlarmManager 闹钟不跨重启；跨天后「逾期每天一次」和未来任务的闹钟也需要重排。
 * 没有这个 receiver，用户设了「明天 9 点」但明天没打开 App 就永远不会响。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val todos = TodoStore.load(ctx)
                ReminderScheduler.reschedule(ctx, todos)
            }
        }
    }
}
