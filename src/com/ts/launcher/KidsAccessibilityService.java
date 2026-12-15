package com.ts.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;

/**
 * 链式开机自启 + 自愈：
 * 1) 系统开机绑定「已启用的无障碍服务」，由 system_server 发起，可绕过 stopped 限制；
 * 2) 部分系统服务（小爱语音/karaoke）开机会用 flattenToString 覆盖无障碍列表，
 *    把本服务踢出。本服务一旦被绑定，就定时检查并在被踢出时把自己写回去，
 *    AccessibilityManagerService 检测到列表变化会重新绑定，从而维持自启链路。
 */
public class KidsAccessibilityService extends AccessibilityService {
    private final Handler handler = new Handler();
    private static final long HEAL_INTERVAL = 3000; // 每 3 秒自检一次

    /** 自愈：把本服务加回已启用无障碍列表（需 WRITE_SECURE_SETTINGS 权限） */
    static void healAccessibilityList(android.content.Context ctx) {
        try {
            final String self = ctx.getPackageName() + "/.KidsAccessibilityService";
            String list = Settings.Secure.getString(ctx.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            boolean changed = false;
            if (list == null || list.trim().isEmpty()) {
                list = self;
                changed = true;
            } else if (!list.contains("com.ts.launcher")) {
                list = (list.endsWith(":") ? list : list + ":") + self;
                changed = true;
            }
            if (changed) {
                Settings.Secure.putString(ctx.getContentResolver(),
                        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list);
                Settings.Secure.putInt(ctx.getContentResolver(),
                        Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            }
        } catch (Throwable ignore) { }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        // 开机时系统绑定较早，延迟确保桌面就绪后拉起答题界面
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!MainActivity.sUnlocked) {
                        MainActivity.bringToFront();
                        startService(new Intent(KidsAccessibilityService.this, GuardService.class));
                    }
                } catch (Throwable ignore) { }
            }
        }, 2500);
        handler.postDelayed(healTask, HEAL_INTERVAL);
    }

    private final Runnable healTask = new Runnable() {
        @Override
        public void run() {
            healAccessibilityList(KidsAccessibilityService.this);
            handler.postDelayed(this, HEAL_INTERVAL);
        }
    };

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // 记录最近前台窗口（排除答题应用自身），供定时答题结束后返回原播放界面。
        try {
            if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
            CharSequence p = event.getPackageName();
            CharSequence cn = event.getClassName();
            if (p == null) return;
            String pkg = p.toString();
            if (pkg.equals(getPackageName())) return;      // 答题界面本身不记录
            if (pkg.startsWith("android.") || pkg.startsWith("com.android.")) return; // 系统弹窗/状态栏等
            String cls = cn == null ? "" : cn.toString();
            StateStore.setLastForeground(this, pkg, cls);
        } catch (Throwable ignore) { }
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(healTask);
        super.onDestroy();
    }
}
