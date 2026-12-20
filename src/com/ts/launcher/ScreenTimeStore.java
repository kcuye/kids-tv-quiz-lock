package com.ts.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * 亮屏时长统计：按天记录屏幕点亮时段，供错题本页面展示当日图表。
 * - 数据存 SharedPreferences，只保留最近 7 天，避免无限增长。
 * - SCREEN_ON 记起点、SCREEN_OFF 落一段；跨午夜自动拆分到两天。
 * - 正在进行的时段在查询时用当前时间临时补算，无需等灭屏。
 */
public final class ScreenTimeStore {
    private static final String PREF = "kidslock_screentime";
    private static final String KEY_DAYS = "days";
    private static final String KEY_ON_AT = "screen_on_at";
    private static final int KEEP_DAYS = 7;
    private static final Object LOCK = new Object();

    private ScreenTimeStore() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static String dateKey(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date(ms));
    }

    /** 屏幕点亮：记录起点（幂等，重复广播不会覆盖） */
    public static void markOn(Context c) {
        synchronized (LOCK) {
            try {
                SharedPreferences s = sp(c);
                if (s.getLong(KEY_ON_AT, 0) != 0) return;
                s.edit().putLong(KEY_ON_AT, System.currentTimeMillis()).commit();
            } catch (Throwable ignore) { }
        }
    }

    /** 屏幕熄灭：把 [起点, now] 落为一段并清空起点 */
    public static void markOff(Context c) {
        synchronized (LOCK) {
            try {
                SharedPreferences s = sp(c);
                long on = s.getLong(KEY_ON_AT, 0);
                if (on <= 0) return;
                s.edit().putLong(KEY_ON_AT, 0).commit();
                long now = System.currentTimeMillis();
                if (now > on) addSegment(c, on, now);
            } catch (Throwable ignore) { }
        }
    }

    /** 进程启动时若屏幕正亮，补记起点（开机后 SCREEN_ON 广播不会重发） */
    public static void markResumeIfScreenOn(Context c) {
        try {
            android.os.PowerManager pm =
                    (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm != null && pm.isScreenOn()) markOn(c);
        } catch (Throwable ignore) { }
    }

    /** 按本地午夜边界拆分时段，写入对应日期 */
    private static void addSegment(Context c, long start, long end) {
        try {
            SharedPreferences s = sp(c);
            JSONObject days;
            try { days = new JSONObject(s.getString(KEY_DAYS, "{}")); }
            catch (Throwable t) { days = new JSONObject(); }
            Calendar cal = Calendar.getInstance();
            long cursor = start;
            while (cursor < end) {
                cal.setTimeInMillis(cursor);
                cal.set(Calendar.HOUR_OF_DAY, 0);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                long dayStart = cal.getTimeInMillis();
                cal.add(Calendar.DAY_OF_MONTH, 1);
                long nextDay = cal.getTimeInMillis();
                long segEnd = Math.min(end, nextDay);
                if (segEnd > cursor) {
                    String key = dateKey(dayStart);
                    JSONArray arr = days.optJSONArray(key);
                    if (arr == null) { arr = new JSONArray(); days.put(key, arr); }
                    arr.put(new JSONArray().put(cursor).put(segEnd));
                }
                cursor = segEnd;
            }
            pruneOld(days);
            s.edit().putString(KEY_DAYS, days.toString()).commit();
        } catch (Throwable ignore) { }
    }

    /**
     * 导入历史时段（补录统计功能启用前的记录）。
     * segments: [[start,end],...] 已完成时段；activeStart: 当前亮屏起点（0 表示当前灭屏）。
     * 按 start 去重，重复导入不会产生重复段。
     */
    public static void importDay(Context c, String date, JSONArray segments, long activeStart) {
        synchronized (LOCK) {
            try {
                SharedPreferences s = sp(c);
                JSONObject days;
                try { days = new JSONObject(s.getString(KEY_DAYS, "{}")); }
                catch (Throwable t) { days = new JSONObject(); }
                JSONArray arr = days.optJSONArray(date);
                if (arr == null) { arr = new JSONArray(); days.put(date, arr); }
                java.util.HashSet<Long> starts = new java.util.HashSet<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONArray p = arr.optJSONArray(i);
                    if (p != null && p.length() >= 1) starts.add(p.optLong(0));
                }
                if (segments != null) {
                    for (int i = 0; i < segments.length(); i++) {
                        JSONArray p = segments.optJSONArray(i);
                        if (p == null || p.length() < 2) continue;
                        long st = p.optLong(0), en = p.optLong(1);
                        if (en <= st || starts.contains(st)) continue;
                        arr.put(new JSONArray().put(st).put(en));
                        starts.add(st);
                    }
                }
                pruneOld(days);
                android.content.SharedPreferences.Editor ed = s.edit().putString(KEY_DAYS, days.toString());
                if (activeStart > 0) ed.putLong(KEY_ON_AT, activeStart);
                ed.commit();
            } catch (Throwable ignore) { }
        }
    }

    /**
     * 覆盖重建某一天的全部时段（用于纠正错误补录）。
     * 直接替换该日期的段落列表，而非追加。
     */
    public static void replaceDay(Context c, String date, JSONArray segments, long activeStart) {
        synchronized (LOCK) {
            try {
                SharedPreferences s = sp(c);
                JSONObject days;
                try { days = new JSONObject(s.getString(KEY_DAYS, "{}")); }
                catch (Throwable t) { days = new JSONObject(); }
                JSONArray arr = new JSONArray();
                if (segments != null) {
                    for (int i = 0; i < segments.length(); i++) {
                        JSONArray p = segments.optJSONArray(i);
                        if (p == null || p.length() < 2) continue;
                        long st = p.optLong(0), en = p.optLong(1);
                        if (en > st) arr.put(new JSONArray().put(st).put(en));
                    }
                }
                days.put(date, arr);
                pruneOld(days);
                android.content.SharedPreferences.Editor ed = s.edit().putString(KEY_DAYS, days.toString());
                if (activeStart > 0) ed.putLong(KEY_ON_AT, activeStart);
                else ed.remove(KEY_ON_AT);
                ed.commit();
            } catch (Throwable ignore) { }
        }
    }

    /** 清理超过 7 天的历史 */
    private static void pruneOld(JSONObject days) {
        try {
            Calendar cutoff = Calendar.getInstance();
            cutoff.add(Calendar.DAY_OF_MONTH, -KEEP_DAYS);
            java.util.Iterator<String> it = days.keys();
            while (it.hasNext()) {
                String k = it.next();
                String[] p = k.split("-");
                if (p.length != 3) continue;
                Calendar d = Calendar.getInstance();
                d.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]));
                if (d.before(cutoff)) it.remove();
            }
        } catch (Throwable ignore) { }
    }

    /**
     * 当日统计：{date, count, totalMinutes, segments:[{start,end,minutes,label,active}]}
     * minutes 保留一位小数，与历史图表口径一致。
     */
    public static JSONObject today(Context c) {
        JSONObject out = new JSONObject();
        JSONArray segs = new JSONArray();
        long totalMs = 0;
        SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.getDefault());
        try {
            SharedPreferences s = sp(c);
            String key = dateKey(System.currentTimeMillis());
            JSONObject days;
            try { days = new JSONObject(s.getString(KEY_DAYS, "{}")); }
            catch (Throwable t) { days = new JSONObject(); }
            JSONArray arr = days.optJSONArray(key);
            if (arr == null) arr = new JSONArray();
            long on = s.getLong(KEY_ON_AT, 0);
            long now = System.currentTimeMillis();
            boolean hasActive = on > 0 && now > on;
            if (hasActive) {
                JSONArray tmp = new JSONArray();
                for (int i = 0; i < arr.length(); i++) tmp.put(arr.opt(i));
                tmp.put(new JSONArray().put(on).put(now));
                arr = tmp;
            }
            for (int i = 0; i < arr.length(); i++) {
                JSONArray pair = arr.optJSONArray(i);
                if (pair == null || pair.length() < 2) continue;
                long st = pair.optLong(0), en = pair.optLong(1);
                if (en <= st) continue;
                double min = Math.round((en - st) / 60000.0 * 10) / 10.0;
                if (min < 0.1) min = 0.1;
                JSONObject seg = new JSONObject();
                seg.put("start", st);
                seg.put("end", en);
                seg.put("minutes", min);
                seg.put("label", hm.format(new Date(st)) + "–" + hm.format(new Date(en)));
                seg.put("active", hasActive && i == arr.length() - 1);
                segs.put(seg);
                totalMs += (en - st);
            }
            double totalMin = Math.round(totalMs / 60000.0 * 10) / 10.0;
            out.put("date", key);
            out.put("count", segs.length());
            out.put("totalMinutes", totalMin);
            out.put("totalLabel", totalLabel(totalMin));
            out.put("segments", segs);
        } catch (Throwable t) {
            try {
                out.put("date", dateKey(System.currentTimeMillis()));
                out.put("count", 0);
                out.put("totalMinutes", 0.0);
                out.put("totalLabel", "0 分");
                out.put("segments", segs);
            } catch (Throwable ignore) { }
        }
        return out;
    }

    /** 把分钟数格式化为「X小时Y分」或「X分」，不足 1 分钟显示「不足 1 分」 */
    private static String totalLabel(double min) {
        if (min < 1) return "不足 1 分";
        if (min < 60) return (Math.round(min * 10) / 10.0) + " 分";
        long whole = Math.round(min);
        return (whole / 60) + " 小时 " + (whole % 60) + " 分";
    }
}
