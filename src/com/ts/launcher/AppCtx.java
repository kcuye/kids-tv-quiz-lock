package com.ts.launcher;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

/** 全局 Context，供守护服务/静态拉回使用；进程启动时自愈无障碍启用列表 */
public class AppCtx extends Application {
    private static Context ctx;
    private final ScreenReceiver screenReceiver = new ScreenReceiver();

    @Override public void onCreate() {
        super.onCreate();
        ctx = getApplicationContext();
        // 亮屏统计：进程启动时若屏幕正亮，补记起点（开机后的 SCREEN_ON 广播不会重发）
        ScreenTimeStore.markResumeIfScreenOn(ctx);
        // 进程一旦启动（开机被系统绑定服务 / 广播 / 手动点开），立即把无障碍列表补回，
        // 抵消小爱语音、karaoke 等系统服务开机时的 flattenToString 覆盖。
        KidsAccessibilityService.healAccessibilityList(ctx);
        // 启动局域网错题库导出服务（进程一活即可从电脑浏览器访问）
        try { ctx.startService(new Intent(ctx, WrongHttpService.class)); } catch (Throwable ignore) { }

        // ★v6★ 动态注册亮灭屏：Android 9 对静态隐式广播有限制，
        // 进程常驻期间用动态注册兜底，确保待机唤醒一定能走到重新锁定逻辑。
        try {
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_SCREEN_ON);
            registerReceiver(screenReceiver, f);
        } catch (Throwable ignore) { }
    }

    public static Context get() { return ctx; }
}
