package com.ts.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Log;

/**
 * 开机 / 待机唤醒自启（移植自社区 cleanyourtv 启动桥机制）。
 * 本机固件在 HOME 解析阶段过滤第三方包名，只有 com.ts.launcher 被接受为 HOME。
 * 本应用本身就是选定 HOME，开机/待机唤醒时系统解析 HOME 到本应用；
 * 这里再补一次显式启动，确保答题界面可靠弹出。
 * 只在"本应用确实是当前选定 HOME"时才动作，避免误触发。
 */
public class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "KidsLockBoot";
    private static final String ACTION_STR_BOOT = "mitv.action.STR_BOOT_COMPLETED";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (action == null) return;
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)
                || ACTION_STR_BOOT.equals(action);
        if (!boot) return;

        // 校验：只有自己是当前选定 HOME 时才启动（社区 StartupPolicy 机制）
        if (!isSelectedHome(context)) {
            Log.i(TAG, "not selected home, skip: " + action);
            return;
        }

        // 开机/重启/待机恢复：家长模式失效，恢复答题要求
        StateStore.clearParentMode(context);

        // ★取消上次关机前遗留的 20 分钟闹钟★：RTC_WAKEUP 闹钟会在开机/待机恢复时补发，
        // 若不取消，会在开机瞬间以 source=timer 再弹一次答题，与 boot 答题叠加成「两次答题」。
        MainActivity.cancelNextQuiz(context);

        // 补回无障碍启用列表（保底，主链路已不依赖它）
        try { KidsAccessibilityService.healAccessibilityList(context); } catch (Exception ignore) {}

        // ★只有当系统没有自动拉起答题界面时才补拉★：本应用是默认 HOME，系统开机自身
        // 就会启动 MainActivity（uid 0 的 HOME 启动），无障碍/输入法服务也会拉起。
        // 若答题界面已在运行且未解锁，就别再发带 boot extra 的启动，避免重新抽题。
        if (MainActivity.isQuizActive()) {
            Log.i(TAG, "quiz already active, skip duplicate start: " + action);
        } else {
            Intent i = new Intent(context, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            i.putExtra(TimerReceiver.EXTRA_SOURCE, TimerReceiver.SOURCE_BOOT);
            try { context.startActivity(i); Log.i(TAG, "opened quiz after " + action); }
            catch (Exception e) { Log.w(TAG, "start activity failed", e); }
        }
        try { context.startService(new Intent(context, GuardService.class)); } catch (Exception ignore) {}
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
