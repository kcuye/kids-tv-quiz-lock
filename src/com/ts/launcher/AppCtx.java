package com.ts.launcher;

import android.app.Application;
import android.content.Context;
import android.content.Intent;

/** 全局 Context，供守护服务/静态拉回使用；进程启动时自愈无障碍启用列表 */
public class AppCtx extends Application {
    private static Context ctx;
    @Override public void onCreate() {
        super.onCreate();
        ctx = getApplicationContext();
        // 进程一旦启动（开机被系统绑定服务 / 广播 / 手动点开），立即把无障碍列表补回，
        // 抵消小爱语音、karaoke 等系统服务开机时的 flattenToString 覆盖。
        KidsAccessibilityService.healAccessibilityList(ctx);
        // 启动局域网错题库导出服务（进程一活即可从电脑浏览器访问）
        try { ctx.startService(new Intent(ctx, WrongHttpService.class)); } catch (Throwable ignore) { }
    }
    public static Context get() { return ctx; }
}
