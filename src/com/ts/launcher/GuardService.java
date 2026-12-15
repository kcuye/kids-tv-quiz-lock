package com.ts.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;

/**
 * 前台守护服务：定时检查答题界面是否在前台。
 * 未解锁且界面不在前台（被 Home/最近任务/其他应用切走）→ 立刻拉回。
 */
public class GuardService extends Service {
    private static final String CHANNEL_ID = "kidslock_guard";
    private Handler handler = new Handler();
    private static final long CHECK_INTERVAL = 1000; // 每 1 秒检查

    private int healCounter = 0;
    private final Runnable checkTask = new Runnable() {
        @Override
        public void run() {
            if (!MainActivity.sUnlocked && !MainActivity.sActivityVisible) {
                // 未解锁且界面不在前台 → 拉回
                MainActivity.bringToFront();
                forceMoveTaskToFront();
            }
            // 每 3 秒自检一次无障碍列表，被系统服务覆盖则写回（自愈开机自启链路）
            if (++healCounter >= 3) {
                healCounter = 0;
                KidsAccessibilityService.healAccessibilityList(GuardService.this);
            }
            handler.postDelayed(this, CHECK_INTERVAL);
        }
    };

    /** 找到本应用的 task 并强制移到前台 */
    private void forceMoveTaskToFront() {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager)
                    getSystemService(Context.ACTIVITY_SERVICE);
            // Android 5+ getRunningTasks 受限，但仍可拿到本应用 task
            for (android.app.ActivityManager.RunningTaskInfo info : am.getRunningTasks(20)) {
                if (info.topActivity != null
                        && "com.ts.launcher".equals(info.topActivity.getPackageName())) {
                    am.moveTaskToFront(info.id, 0);
                    return;
                }
                if (info.baseActivity != null
                        && "com.ts.launcher".equals(info.baseActivity.getPackageName())) {
                    am.moveTaskToFront(info.id, 0);
                    return;
                }
            }
        } catch (Exception ignore) { }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1001, buildNotification());
        handler.removeCallbacks(checkTask);
        handler.postDelayed(checkTask, CHECK_INTERVAL);
        return START_STICKY; // 被杀后系统尝试重启
    }

    private Notification buildNotification() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "答题守护",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("未答对 5 题前保持答题界面在前台");
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(ch);
            b = new Notification.Builder(this, CHANNEL_ID);
        } else {
            b = new Notification.Builder(this);
        }
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT);
        return b.setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("答题看电视 · 守护中")
                .setContentText("答对 5 题前，答题界面将保持在前台")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(checkTask);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
