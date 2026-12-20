package com.ts.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Log;

/**
 * 开机 / 重启 / 待机唤醒自启（移植自社区 cleanyourtv 启动桥机制）。
 * 本机固件在 HOME 解析阶段过滤第三方包名，只有 com.ts.launcher 被接受为 HOME。
 *
 * v6 修复「待机后答题消失」：
 * 1) 旧版在 isQuizActive() 为真时跳过补拉，结果桌面盖住答题界面；
 * 2) 旧版从未重置进程内残留的 sUnlocked，系统按 HOME 拉起 MainActivity 时
 *    onCreate 直接 launchRealHome() 放行。
 * 现在由 handleResume() 统一处理：无条件重置放行状态 + 发带 FORCE_RESET 的
 * Intent 强制置顶答题界面；BOOT/STR/SCREEN_ON 三条触发链都走这里。
 */
public class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "KidsLockBoot";
    private static final String ACTION_STR_BOOT = "mitv.action.STR_BOOT_COMPLETED";
    /** 熄屏超过该时长才视为「待机/关机」，避免普通亮灭屏反复重新锁定 */
    private static final long STANDBY_THRESHOLD_MS = 2000;

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (action == null) return;

        if (Intent.ACTION_SCREEN_OFF.equals(action)) {
            ScreenTimeStore.markOff(context);            // 亮屏统计：落一段
            StateStore.markScreenOff(context);
            return;
        }
        if (Intent.ACTION_SCREEN_ON.equals(action)) {
            ScreenTimeStore.markOn(context);             // 亮屏统计：记起点
            long offAt = StateStore.getScreenOffAt(context);
            if (offAt <= 0) return;                       // 无熄屏记录，不是待机唤醒
            if (System.currentTimeMillis() - offAt < STANDBY_THRESHOLD_MS) return;
            StateStore.clearScreenOff(context);           // 先清，避免 repeated SCREEN_ON 重复触发
            handleResume(context, "screen_on");
            return;
        }

        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)
                || ACTION_STR_BOOT.equals(action);
        if (!boot) return;
        // 关机的起点也记下来：即便本广播晚于系统 HOME 拉起，Activity 的 onCreate 也能兜底识别
        StateStore.markScreenOff(context);
        handleResume(context, action);
    }

    /** 统一的开机/待机唤醒处理：无条件重置放行状态 + 强制置顶答题界面 */
    static void handleResume(Context context, String reason) {
        if (!isSelectedHome(context)) {
            Log.i(TAG, "not selected home, skip: " + reason);
            return;
        }

        // 无条件解除放行；正在答题则保留题目，已解锁则标记需重建
        MainActivity.resetForNewSession(context);

        // 补回无障碍启用列表（保底，主链路已不依赖它）
        try { KidsAccessibilityService.healAccessibilityList(context); } catch (Exception ignore) { }

        // ★不再因 isQuizActive() 跳过★：Activity 可能仍在后台而桌面在前台，
        // 必须发一个带 FORCE_RESET 的 Intent，让 onCreate/onNewIntent 可靠置顶。
        Intent i = new Intent(context, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        i.putExtra(TimerReceiver.EXTRA_SOURCE, TimerReceiver.SOURCE_BOOT);
        i.putExtra(TimerReceiver.EXTRA_FORCE_RESET, true);
        try {
            context.startActivity(i);
            Log.i(TAG, "force quiz to front after " + reason);
        } catch (Exception e) {
            Log.w(TAG, "start activity failed", e);
        }

        try { context.startService(new Intent(context, GuardService.class)); } catch (Exception ignore) { }
        // 开机即启动错题导出常驻服务，确保断电重启后局域网随时可访问 :8765
        try { context.startService(new Intent(context, WrongHttpService.class)); }
        catch (Exception e) { Log.w(TAG, "start http service failed", e); }
    }

    /** 当前系统的选定 HOME 是否是本应用 */
    private static boolean isSelectedHome(Context context) {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo info = context.getPackageManager()
                    .resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            if (info == null || info.activityInfo == null) return false;
            return context.getPackageName().equals(info.activityInfo.packageName);
        } catch (Exception e) {
            return false;
        }
    }
}
