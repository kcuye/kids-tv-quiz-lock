package com.ts.launcher;

import android.content.Intent;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.view.View;

/**
 * 输入法链式自启（破解冷启动死锁）：
 * 系统开机必定绑定「默认输入法」，这条绑定由 InputMethodManagerService 发起，
 * 走白名单，不受 stopped 限制（日志证据：冷启动 Start proc for SogouIME）。
 * 把本应用设为默认输入法后，开机绑定会启动本进程，在 onCreate 里：
 *   1) 自愈无障碍列表（把 KidsAccessibilityService 写回，恢复第一重链路）
 *   2) 拉起答题界面 + 启动守护服务
 *   3) 进程常驻期间持续自愈 + 兜底拉起
 */
public class KidsIME extends InputMethodService {
    private final Handler handler = new Handler();

    @Override
    public void onCreate() {
        super.onCreate();
        // 进程一旦被系统绑定启动，立即自愈无障碍列表
        try { KidsAccessibilityService.healAccessibilityList(this); } catch (Throwable ignore) { }
        // 等桌面就绪后拉起答题界面
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    if (!MainActivity.sUnlocked) {
                        MainActivity.bringToFront();
                        startService(new Intent(KidsIME.this, GuardService.class));
                    }
                } catch (Throwable ignore) { }
            }
        }, 3000);
        // 常驻期间持续自愈 + 兜底拉起
        handler.postDelayed(healTask, 4000);
    }

    private final Runnable healTask = new Runnable() {
        @Override public void run() {
            try { KidsAccessibilityService.healAccessibilityList(KidsIME.this); } catch (Throwable ignore) { }
            try {
                if (!MainActivity.sUnlocked && !MainActivity.sActivityVisible) {
                    MainActivity.bringToFront();
                }
            } catch (Throwable ignore) { }
            handler.postDelayed(this, 4000);
        }
    };

    @Override
    public View onCreateInputView() {
        // 最小键盘视图：保证输入法可正常绑定，不因无输入视图异常
        return super.onCreateInputView();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(healTask);
        super.onDestroy();
    }
}
