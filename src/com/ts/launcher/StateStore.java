package com.ts.launcher;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 轻量运行状态存储（SharedPreferences）。
 * 1) 家长模式：本次观看期间免答题，开机/重启/待机恢复时由 BootReceiver 清除。
 * 2) 最近前台窗口：由无障碍服务记录，供 20 分钟定时答题结束后返回原播放界面。
 */
public final class StateStore {
    private static final String PREF = "kidslock_state";
    private static final String KEY_PARENT_MODE = "parent_mode";
    private static final String KEY_LAST_FG_PKG = "last_fg_pkg";
    private static final String KEY_LAST_FG_CLS = "last_fg_cls";
    private static final String KEY_LAST_FG_TIME = "last_fg_time";
    private static final Object LOCK = new Object();

    private StateStore() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 家长模式是否开启（本次观看期间不答题） */
    public static boolean isParentMode(Context c) {
        synchronized (LOCK) {
            try { return sp(c).getBoolean(KEY_PARENT_MODE, false); }
            catch (Throwable t) { return false; }
        }
    }

    /** 开启/关闭家长模式 */
    public static void setParentMode(Context c, boolean on) {
        synchronized (LOCK) {
            try { sp(c).edit().putBoolean(KEY_PARENT_MODE, on).commit(); } catch (Throwable ignore) { }
        }
    }

    /** 清除家长模式（开机/重启/待机恢复时调用） */
    public static void clearParentMode(Context c) { setParentMode(c, false); }

    /** 记录最近的前台非本应用窗口（由无障碍服务调用） */
    public static void setLastForeground(Context c, String pkg, String cls) {
        if (pkg == null || pkg.trim().isEmpty()) return;
        synchronized (LOCK) {
            try {
                sp(c).edit()
                        .putString(KEY_LAST_FG_PKG, pkg)
                        .putString(KEY_LAST_FG_CLS, cls == null ? "" : cls)
                        .putLong(KEY_LAST_FG_TIME, System.currentTimeMillis())
                        .commit();
            } catch (Throwable ignore) { }
        }
    }

    /** 读取最近前台窗口，返回 {pkg, cls}；超过 4 小时视为过期，返回 null */
    public static String[] getLastForeground(Context c) {
        synchronized (LOCK) {
            try {
                SharedPreferences s = sp(c);
                String pkg = s.getString(KEY_LAST_FG_PKG, "");
                String cls = s.getString(KEY_LAST_FG_CLS, "");
                long t = s.getLong(KEY_LAST_FG_TIME, 0);
                if (pkg == null || pkg.trim().isEmpty()) return null;
                if (t <= 0 || System.currentTimeMillis() - t > 4L * 60 * 60 * 1000) return null;
                return new String[]{pkg, cls};
            } catch (Throwable t) { return null; }
        }
    }
}
