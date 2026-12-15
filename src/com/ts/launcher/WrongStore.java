package com.ts.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 错题库：以 SharedPreferences 持久化，进程重启/关机不丢。
 * 结构：JSON 数组，每题一条 {subject,text,opts,answer,wrong,count,last}。
 * 按题干去重：同一题反复答错只累加 count 并更新最近时间/最近错选。
 */
public final class WrongStore {
    private static final String PREF = "kidslock_wrong";
    private static final String KEY = "items";
    private static final Object LOCK = new Object();

    private WrongStore() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 记录一次答错 */
    public static void addWrong(Context c, Questions.Q q, int chosenPos) {
        if (q == null) return;
        synchronized (LOCK) {
            try {
                SharedPreferences s = sp(c);
                JSONArray arr = new JSONArray(s.getString(KEY, "[]"));
                JSONObject hit = null;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null && q.text.equals(o.optString("text"))) { hit = o; break; }
                }
                String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());
                if (hit == null) {
                    JSONObject o = new JSONObject();
                    o.put("subject", q.subject == null ? "" : q.subject);
                    o.put("text", q.text);
                    JSONArray opts = new JSONArray();
                    if (q.opts != null) for (String op : q.opts) opts.put(op == null ? "" : op);
                    o.put("opts", opts);
                    o.put("answer", q.answer);
                    o.put("wrong", chosenPos);
                    o.put("count", 1);
                    o.put("last", now);
                    arr.put(o);
                } else {
                    int n = hit.optInt("count", 0) + 1;
                    hit.put("count", n);
                    hit.put("wrong", chosenPos);
                    hit.put("last", now);
                }
                s.edit().putString(KEY, arr.toString()).commit();
            } catch (Throwable ignore) { }
        }
    }

    /** 读取全部错题 */
    public static JSONArray all(Context c) {
        synchronized (LOCK) {
            try {
                return new JSONArray(sp(c).getString(KEY, "[]"));
            } catch (Throwable t) {
                return new JSONArray();
            }
        }
    }

    public static int count(Context c) {
        return all(c).length();
    }

    /** 清空错题库 */
    public static void clear(Context c) {
        synchronized (LOCK) {
            try { sp(c).edit().putString(KEY, "[]").commit(); } catch (Throwable ignore) { }
        }
    }

    static String optLetter(int idx) {
        return (idx >= 0 && idx < 26) ? String.valueOf((char) ('A' + idx)) : "-";
    }
}
