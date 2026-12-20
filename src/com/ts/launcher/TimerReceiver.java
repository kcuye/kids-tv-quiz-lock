package com.ts.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 看满 20 分钟：重新弹出答题界面；家长模式下本次观看直接跳过答题。 */
public class TimerReceiver extends BroadcastReceiver {
    public static final String EXTRA_SOURCE = "quiz_source";
    public static final String EXTRA_RESUME_PKG = "resume_pkg";
    public static final String EXTRA_RESUME_CLS = "resume_cls";
    public static final String SOURCE_TIMER = "timer";
    public static final String SOURCE_BOOT = "boot";
    /** 开机/待机唤醒标记：强制重置放行状态并置顶答题，即使进程内 sUnlocked 残留 */
    public static final String EXTRA_FORCE_RESET = "force_reset";

    @Override
    public void onReceive(Context context, Intent intent) {
        // 家长模式：本次观看期间不答题，保持放行状态并继续排下一次 20 分钟检查
        if (StateStore.isParentMode(context)) {
            MainActivity.sUnlocked = true;
            MainActivity.sActivityVisible = false;
            MainActivity.scheduleNextQuiz(context);
            return;
        }

        // 正常模式：回到未解锁、需答题状态
        MainActivity.sUnlocked = false;
        MainActivity.sActivityVisible = false;

        // 先恢复守护服务，避免答题界面被 Home / 最近任务切走
        try {
            context.startService(new Intent(context, GuardService.class));
        } catch (Exception ignore) { }

        // 带上"来源=定时答题"和"答题前原播放界面"，答完据此返回原内容而非桌面
        Intent i = new Intent(context, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra(EXTRA_SOURCE, SOURCE_TIMER);
        String[] fg = StateStore.getLastForeground(context);
        if (fg != null) {
            i.putExtra(EXTRA_RESUME_PKG, fg[0]);
            i.putExtra(EXTRA_RESUME_CLS, fg[1]);
        }

        // ★只启动一次★：原来这里既有 context.startActivity(i) 又有 bringToFront(i)，
        // 两次都带 source=timer extra，导致 MainActivity 收到两个启动请求、重新抽题，
        // 表现为「答题出现两次/进度被重置」。i 已带 CLEAR_TOP|SINGLE_TOP|NEW_TASK，
        // 单次 startActivity 即可可靠置顶答题界面。
        try { context.startActivity(i); } catch (Exception ignore) { }
    }
}
