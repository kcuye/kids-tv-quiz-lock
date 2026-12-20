package com.ts.launcher;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 局域网错题库导出服务：浏览器访问 http://<电视IP>:8765 查看错题表格，
 * /export.csv 下载 CSV（Excel 可直接打开），/clear 清空。纯本地，无需外网。
 */
public class WrongHttpService extends Service {
    private static final int PORT = 8765;
    private static final String TAG = "WrongHttp";
    private static final String PARENT_PIN = "381820047"; // 家长模式密码（9 位）
    private static final String IMPORT_TOKEN = "kidslock-import-2026"; // 历史时段导入令牌
    private static final String CHANNEL_ID = "kidslock_wrong_http";
    private static final int NOTIFY_ID = 9001;
    private ServerSocket server;
    private volatile boolean running = false;
    private boolean starting = false;

    @Override
    public void onCreate() {
        super.onCreate();
        startForegroundCompat();   // 常驻前台服务：系统不会因内存回收杀掉，开机即可访问
        startServer();
    }

    /** 以最低优先级常驻通知的方式把自己提升为前台服务（保活） */
    private void startForegroundCompat() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                android.app.NotificationChannel ch = new android.app.NotificationChannel(
                        CHANNEL_ID, "错题导出服务", android.app.NotificationManager.IMPORTANCE_MIN);
                ch.setDescription("局域网错题库导出服务，访问 http://电视IP:8765");
                android.app.NotificationManager nm =
                        (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.createNotificationChannel(ch);
            }
            android.app.Notification.Builder b;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                b = new android.app.Notification.Builder(this, CHANNEL_ID);
            } else {
                b = new android.app.Notification.Builder(this);
            }
            android.app.Notification n = b
                    .setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle("答题看电视 · 错题服务运行中")
                    .setContentText("局域网访问 http://电视IP:8765 导出错题")
                    .setPriority(android.app.Notification.PRIORITY_MIN)
                    .setOngoing(true)
                    .build();
            startForeground(NOTIFY_ID, n);
        } catch (Throwable t) {
            android.util.Log.e(TAG, "startForeground failed: " + t);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startServer();  // 内部已防重复
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        running = false;
        try { if (server != null) server.close(); } catch (Throwable ignore) { }
        try { stopForeground(true); } catch (Throwable ignore) { }
        super.onDestroy();
    }

    /** 找到本机局域网 IPv4 地址（仅用于日志显示实际访问地址） */
    private static String findLocalIPv4() {
        try {
            java.util.Enumeration<java.net.NetworkInterface> nis =
                    java.net.NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                java.net.NetworkInterface ni = nis.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                java.util.Enumeration<java.net.InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    java.net.InetAddress a = addrs.nextElement();
                    if (a instanceof java.net.Inet4Address && !a.isLoopbackAddress()) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (Throwable ignore) { }
        return "127.0.0.1";
    }

    private synchronized void startServer() {
        // 防止 onCreate/onStartCommand 重复启动：第二个线程 bind 失败会把 running
        // 置 false，导致第一个线程的 accept 循环退出，socket 残留 LISTEN 却无人处理。
        if (starting || (running && server != null && !server.isClosed())) return;
        starting = true;
        new Thread(new Runnable() {
            @Override public void run() {
                ServerSocket local = null;
                try {
                    // 绑定 IPv4 通配地址 0.0.0.0：无论电视 IP 怎么变、有几块网卡都能监听，
                    // 用 getByAddress(new byte[]{0,0,0,0}) 强制 AF_INET，避免 Android
                    // 把 "0.0.0.0" 解析成 IPv6 socket 导致 IPv4 客户端连不上。
                    java.net.InetAddress anyV4 = java.net.InetAddress.getByAddress(new byte[]{0,0,0,0});
                    android.util.Log.i(TAG, "binding to 0.0.0.0:" + PORT + " (local ip=" + findLocalIPv4() + ")");
                    local = new ServerSocket();
                    local.setReuseAddress(true);
                    local.bind(new InetSocketAddress(anyV4, PORT));
                    server = local;
                    running = true;
                    starting = false;
                    while (running && !local.isClosed()) {
                        try {
                            final Socket s = local.accept();
                            new Thread(new Runnable() {
                                @Override public void run() { handle(s); }
                            }).start();
                        } catch (Throwable t) {
                            if (running) { try { Thread.sleep(200); } catch (Throwable ignore) { } }
                        }
                    }
                } catch (Throwable t) {
                    android.util.Log.e(TAG, "server error: " + t);
                    if (local != null) try { local.close(); } catch (Throwable ignore) { }
                    if (server == local) server = null;
                    running = false;
                    starting = false;
                }
            }
        }, "wrong-http").start();
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(8000);
            InputStream in = s.getInputStream();
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.ISO_8859_1));
            String line = br.readLine();
            if (line == null) { s.close(); return; }
            String[] parts = line.split(" ");
            String method = parts.length > 0 ? parts[0] : "GET";
            String path = parts.length > 1 ? parts[1] : "/";
            // 读完请求头（记录 Content-Length 以解析 POST 表单）
            int contentLength = 0;
            while ((line = br.readLine()) != null && line.length() > 0) {
                String low = line.toLowerCase(Locale.ROOT);
                if (low.startsWith("content-length:")) {
                    try { contentLength = Integer.parseInt(line.substring(line.indexOf(':') + 1).trim()); }
                    catch (Throwable ignore) { }
                }
            }
            String postBody = "";
            if ("POST".equalsIgnoreCase(method) && contentLength > 0) {
                char[] buf = new char[contentLength];
                int off = 0;
                while (off < buf.length) {
                    int n = br.read(buf, off, buf.length - off);
                    if (n <= 0) break;
                    off += n;
                }
                postBody = new String(buf, 0, off);
            }
            // 取查询参数
            String query = "";
            int q = path.indexOf('?');
            if (q >= 0) { query = path.substring(q + 1); path = path.substring(0, q); }

            byte[] body;
            String ctype;
            if (path.equals("/parent")) {
                String msg = "";
                if ("POST".equalsIgnoreCase(method)) {
                    String pin = formValue(postBody, "pin");
                    String action = formValue(postBody, "action");
                    if (!PARENT_PIN.equals(pin)) {
                        msg = "密码错误，请重新输入。";
                    } else {
                        boolean on = "on".equals(action);
                        StateStore.setParentMode(this, on);
                        if (on) {
                            MainActivity.applyParentMode(); // 正在答题则立即放行，本次观看不再答题
                            msg = "家长模式已开启：本次观看期间不再答题。";
                        } else {
                            msg = "家长模式已关闭：恢复答题要求。";
                        }
                    }
                }
                body = parentPage(this, msg).getBytes(StandardCharsets.UTF_8);
                ctype = "text/html; charset=utf-8";
            } else if (path.equals("/export.csv")) {
                body = csv(this).getBytes(StandardCharsets.UTF_8);
                ctype = "text/csv; charset=utf-8";
            } else if (path.equals("/clear") && query.contains("confirm=1")) {
                WrongStore.clear(this);
                body = redirectPage();
                ctype = "text/html; charset=utf-8";
            } else if (path.equals("/api.json")) {
                body = WrongStore.all(this).toString().getBytes(StandardCharsets.UTF_8);
                ctype = "application/json; charset=utf-8";
            } else if (path.equals("/screentime.json")) {
                body = ScreenTimeStore.today(this).toString().getBytes(StandardCharsets.UTF_8);
                ctype = "application/json; charset=utf-8";
            } else if (path.equals("/rebuild")) {
                String result;
                if (!IMPORT_TOKEN.equals(formValue(query, "token"))) {
                    result = "{\"ok\":false,\"msg\":\"bad token\"}";
                } else {
                    try {
                        JSONObject o = new JSONObject(postBody);
                        String date = o.optString("date");
                        JSONArray segs = o.optJSONArray("segments");
                        long activeStart = o.optLong("activeStart", 0);
                        ScreenTimeStore.replaceDay(this, date, segs, activeStart);
                        result = "{\"ok\":true,\"msg\":\"rebuilt\"}";
                    } catch (Throwable t) {
                        result = "{\"ok\":false,\"msg\":\"bad json: " + t + "\"}";
                    }
                }
                body = result.getBytes(StandardCharsets.UTF_8);
                ctype = "application/json; charset=utf-8";
            } else if (path.equals("/import")) {
                String result;
                if (!IMPORT_TOKEN.equals(formValue(query, "token"))) {
                    result = "{\"ok\":false,\"msg\":\"bad token\"}";
                } else {
                    try {
                        JSONObject o = new JSONObject(postBody);
                        String date = o.optString("date");
                        JSONArray segs = o.optJSONArray("segments");
                        long activeStart = o.optLong("activeStart", 0);
                        ScreenTimeStore.importDay(this, date, segs, activeStart);
                        result = "{\"ok\":true,\"msg\":\"imported\"}";
                    } catch (Throwable t) {
                        result = "{\"ok\":false,\"msg\":\"bad json: " + t + "\"}";
                    }
                }
                body = result.getBytes(StandardCharsets.UTF_8);
                ctype = "application/json; charset=utf-8";
            } else {
                body = page(this).getBytes(StandardCharsets.UTF_8);
                ctype = "text/html; charset=utf-8";
            }
            StringBuilder head = new StringBuilder();
            head.append("HTTP/1.1 200 OK\r\n");
            head.append("Content-Type: ").append(ctype).append("\r\n");
            head.append("Content-Length: ").append(body.length).append("\r\n");
            head.append("Cache-Control: no-store\r\n");
            if (path.equals("/export.csv")) {
                head.append("Content-Disposition: attachment; filename=\"wrong-questions.csv\"\r\n");
            }
            head.append("Connection: close\r\n\r\n");
            OutputStream os = s.getOutputStream();
            os.write(head.toString().getBytes(StandardCharsets.ISO_8859_1));
            os.write(body);
            os.flush();
        } catch (Throwable ignore) {
        } finally {
            try { s.close(); } catch (Throwable ignore) { }
        }
    }

    private static byte[] redirectPage() {
        return ("<html><head><meta http-equiv=\"refresh\" content=\"0;url=/\"></head>"
                + "<body>已清空，正在返回... <a href=\"/\">返回</a></body></html>")
                .getBytes(StandardCharsets.UTF_8);
    }

    /** 解析 application/x-www-form-urlencoded 表单字段 */
    private static String formValue(String body, String key) {
        if (body == null) return "";
        String[] pairs = body.split("&");
        for (String pair : pairs) {
            int eq = pair.indexOf('=');
            if (eq < 0) continue;
            if (!key.equals(pair.substring(0, eq))) continue;
            String v = pair.substring(eq + 1);
            try { return java.net.URLDecoder.decode(v, "UTF-8"); }
            catch (Throwable t) { return v; }
        }
        return "";
    }

    /** 家长模式页面：校验 9 位密码后开启/关闭本次观看免答题 */
    private static String parentPage(Context c, String msg) {
        boolean on = StateStore.isParentMode(c);
        StringBuilder h = new StringBuilder();
        h.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">");
        h.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">");
        h.append("<title>家长模式 · 答题看电视</title><style>");
        h.append("*{box-sizing:border-box}body{margin:0;font-family:-apple-system,'Microsoft YaHei',sans-serif;background:#f5f6f8;color:#222}");
        h.append(".wrap{max-width:560px;margin:0 auto;padding:30px 18px 60px}");
        h.append("h1{font-size:24px;margin:0 0 6px}.sub{color:#888;font-size:14px;margin-bottom:22px}");
        h.append(".card{background:#fff;border-radius:10px;padding:22px;box-shadow:0 1px 3px rgba(0,0,0,.06)}");
        h.append("label{display:block;font-size:14px;color:#555;margin-bottom:8px}");
        h.append("input[type=password]{width:100%;padding:12px 14px;font-size:20px;letter-spacing:6px;border:1px solid #ddd;border-radius:8px;margin-bottom:18px}");
        h.append(".bar{display:flex;gap:10px;flex-wrap:wrap}");
        h.append("button{padding:11px 18px;border-radius:8px;border:0;font-size:15px;cursor:pointer}");
        h.append(".primary{background:#1a73e8;color:#fff}.danger{background:#fff;color:#c0392b;border:1px solid #e0b4b0}");
        h.append(".state{display:inline-block;padding:3px 10px;border-radius:4px;font-size:14px;margin-bottom:16px}");
        h.append(".on{background:#e6f4ea;color:#1e8449}.off{background:#eee;color:#777}");
        h.append(".msg{color:#c0392b;font-size:14px;min-height:20px;margin:0 0 12px}");
        h.append(".note{font-size:13px;color:#888;line-height:1.6;margin-top:20px}");
        h.append("a{color:#1a73e8;font-size:14px;text-decoration:none}");
        h.append("</style></head><body><div class=\"wrap\">");
        h.append("<h1>🔒 家长模式</h1><div class=\"sub\">答题看电视 · 本地局域网设置</div>");
        h.append("<div class=\"card\">");
        h.append("<div class=\"state ").append(on ? "on" : "off").append("\">当前状态：")
         .append(on ? "已开启（本次观看不答题）" : "未开启").append("</div>");
        h.append("<p class=\"msg\">").append(esc(msg)).append("</p>");
        h.append("<form method=\"post\" action=\"/parent\">");
        h.append("<label for=\"pin\">请输入 9 位家长密码</label>");
        h.append("<input id=\"pin\" type=\"password\" name=\"pin\" inputmode=\"numeric\" pattern=\"[0-9]{9}\" maxlength=\"9\" autocomplete=\"off\" required>");
        h.append("<div class=\"bar\"><button class=\"primary\" type=\"submit\" name=\"action\" value=\"on\">开启免答题</button>");
        h.append("<button class=\"danger\" type=\"submit\" name=\"action\" value=\"off\">关闭免答题</button></div>");
        h.append("</form>");
        h.append("<p class=\"note\">开启后本次观看期间不再弹出答题；重启、关机或待机恢复后自动失效，需重新输入密码。</p>");
        h.append("</div><p><a href=\"/\">← 返回错题本</a></p></div></body></html>");
        return h.toString();
    }

    /** 生成错题网页（清华大学风格简洁表格，手机/电脑自适应） */
    private static String page(Context c) {
        JSONArray arr = WrongStore.all(c);
        StringBuilder h = new StringBuilder();
        h.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">");
        h.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">");
        h.append("<title>错题本 · 答题看电视</title><style>");
        h.append("*{box-sizing:border-box}body{margin:0;font-family:-apple-system,'Microsoft YaHei',sans-serif;background:#f5f6f8;color:#222}");
        h.append(".wrap{max-width:1000px;margin:0 auto;padding:24px 18px 60px}");
        h.append("h1{font-size:24px;margin:0 0 6px}.sub{color:#888;font-size:14px;margin-bottom:20px}");
        h.append(".bar{display:flex;gap:12px;flex-wrap:wrap;margin-bottom:18px}");
        h.append("a.btn,button{display:inline-block;padding:10px 18px;border-radius:8px;text-decoration:none;font-size:14px;border:0;cursor:pointer}");
        h.append(".primary{background:#1a73e8;color:#fff}.danger{background:#fff;color:#c0392b;border:1px solid #e0b4b0}");
        h.append(".card{background:#fff;border-radius:10px;padding:16px 18px;margin-bottom:14px;box-shadow:0 1px 3px rgba(0,0,0,.06)}");
        h.append(".meta{font-size:13px;color:#999;margin-bottom:8px}");
        h.append(".tag{display:inline-block;background:#e8f0fe;color:#1a73e8;border-radius:4px;padding:1px 8px;margin-right:8px}");
        h.append(".q{font-size:17px;font-weight:600;line-height:1.5;margin-bottom:10px}");
        h.append(".opt{font-size:14px;color:#555;padding:3px 0}.opt.right{color:#1e8449;font-weight:600}.opt.wrong{color:#c0392b;text-decoration:line-through}");
        h.append(".empty{text-align:center;color:#aaa;padding:60px 0;font-size:16px}");
        h.append(".cnt{background:#fff3e0;color:#e65100;border-radius:4px;padding:1px 8px}");
        h.append(".st-head{display:flex;align-items:baseline;gap:10px;flex-wrap:wrap;margin-bottom:2px}");
        h.append(".st-title{font-size:16px;font-weight:600;color:#333}");
        h.append(".st-total{font-size:14px;color:#1a73e8;font-weight:600}");
        h.append(".st-count{font-size:13px;color:#999}");
        h.append(".st-empty{color:#aaa;font-size:14px;padding:18px 0 6px}");
        h.append(".st-chart{width:100%;overflow-x:auto}");
        h.append(".st-foot{font-size:12px;color:#aaa;margin-top:8px}");
        h.append("</style></head><body><div class=\"wrap\">");
        h.append("<h1>📚 错题本</h1><div class=\"sub\">答题看电视 · 局域网导出 · 共 <b>").append(arr.length()).append("</b> 道错题");
        h.append(" · 家长模式：<b>").append(StateStore.isParentMode(c) ? "已开启" : "未开启").append("</b></div>");
        h.append("<div class=\"bar\"><a class=\"btn primary\" href=\"/export.csv\">⬇ 导出 CSV</a>");
        h.append("<a class=\"btn\" href=\"/api.json\">查看 JSON</a>");
        h.append("<a class=\"btn\" href=\"/parent\">🔒 家长模式</a>");
        h.append("<a class=\"btn danger\" href=\"/clear?confirm=1\" onclick=\"return confirm('确定清空全部错题？')\">🗑 清空</a></div>");
        h.append(screenTimeCard(c));
        if (arr.length() == 0) {
            h.append("<div class=\"empty\">还没有错题记录。<br>孩子答错的题目会自动收集到这里。</div>");
        } else {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String subject = o.optString("subject");
                String text = o.optString("text");
                int answer = o.optInt("answer", -1);
                int wrong = o.optInt("wrong", -1);
                int count = o.optInt("count", 1);
                String last = o.optString("last");
                JSONArray opts = o.optJSONArray("opts");
                h.append("<div class=\"card\">");
                h.append("<div class=\"meta\"><span class=\"tag\">").append(esc(subject)).append("</span>");
                h.append("错 <span class=\"cnt\">").append(count).append("</span> 次 · 最近 ").append(esc(last)).append("</div>");
                h.append("<div class=\"q\">").append(i + 1).append(". ").append(esc(text)).append("</div>");
                if (opts != null) {
                    for (int k = 0; k < opts.length(); k++) {
                        String cls = "opt";
                        if (k == answer) cls += " right";
                        if (k == wrong && wrong != answer) cls += " wrong";
                        h.append("<div class=\"").append(cls).append("\">")
                         .append(WrongStore.optLetter(k)).append(". ").append(esc(opts.optString(k)));
                        if (k == answer) h.append(" ✓正确答案");
                        if (k == wrong && wrong != answer) h.append(" ✗孩子选的");
                        h.append("</div>");
                    }
                }
                h.append("</div>");
            }
        }
        h.append("</div></body></html>");
        return h.toString();
    }

    /**
     * 当日亮屏时长图表卡片：纯内联 SVG，不依赖任何外网 CDN，局域网离线可用。
     * 数据来自 ScreenTimeStore.today()，每次打开错题页实时生成。
     */
    private static String screenTimeCard(Context c) {
        JSONObject st = ScreenTimeStore.today(c);
        JSONArray segs = st.optJSONArray("segments");
        int count = st.optInt("count", 0);
        String totalLabel = st.optString("totalLabel", "0 分");
        StringBuilder h = new StringBuilder();
        h.append("<div class=\"card\">");
        h.append("<div class=\"st-head\"><span class=\"st-title\">📺 今日亮屏时长</span>");
        h.append("<span class=\"st-total\">").append(esc(totalLabel)).append("</span>");
        h.append("<span class=\"st-count\">共 ").append(count).append(" 段</span></div>");
        if (count == 0 || segs == null || segs.length() == 0) {
            h.append("<div class=\"st-empty\">暂无亮屏记录，屏幕点亮后自动开始统计。</div>");
        } else {
            double maxMin = 0;
            for (int i = 0; i < segs.length(); i++) {
                JSONObject s = segs.optJSONObject(i);
                if (s == null) continue;
                double m = s.optDouble("minutes", 0);
                if (m > maxMin) maxMin = m;
            }
            int n = segs.length();
            int rowH = 30;
            int padTop = 8;
            int width = 620;
            int barX = 150;
            int barMaxW = 380;
            int height = padTop + n * rowH + 8;
            h.append("<div class=\"st-chart\"><svg viewBox=\"0 0 ").append(width).append(" ")
             .append(height).append("\" width=\"100%\" height=\"").append(height)
             .append("\" role=\"img\" aria-label=\"今日亮屏时长柱状图\">");
            for (int i = 0; i < n; i++) {
                JSONObject s = segs.optJSONObject(i);
                if (s == null) continue;
                double m = s.optDouble("minutes", 0);
                boolean active = s.optBoolean("active", false);
                String label = s.optString("label", "");
                int y = padTop + i * rowH;
                int barW = maxMin > 0 ? (int) Math.round(m / maxMin * barMaxW) : 0;
                if (barW < 2) barW = 2;
                String fill = active ? "#20a464" : "#1a73e8";
                h.append("<text x=\"6\" y=\"").append(y + 18).append("\" font-size=\"13\" fill=\"#555\">")
                 .append(esc(label)).append(active ? " ·进行中" : "").append("</text>");
                h.append("<rect x=\"").append(barX).append("\" y=\"").append(y + 4)
                 .append("\" width=\"").append(barW).append("\" height=\"17\" rx=\"4\" fill=\"")
                 .append(fill).append("\"/>");
                h.append("<text x=\"").append(barX + barW + 8).append("\" y=\"").append(y + 18)
                 .append("\" font-size=\"13\" fill=\"#333\">").append(m).append(" 分</text>");
            }
            h.append("</svg></div>");
            h.append("<div class=\"st-foot\">蓝=已完成时段，绿=当前进行中。数据由电视本地记录，每天自动重置。</div>");
        }
        h.append("</div>");
        return h.toString();
    }

    /** 生成 CSV（带 UTF-8 BOM，Excel 直接打开不乱码） */
    private static String csv(Context c) {
        JSONArray arr = WrongStore.all(c);
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("序号,科目,题目,选项A,选项B,选项C,选项D,正确答案,孩子所选,错误次数,最近答错时间\n");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            JSONArray opts = o.optJSONArray("opts");
            String[] os = new String[4];
            if (opts != null) for (int k = 0; k < 4 && k < opts.length(); k++) os[k] = opts.optString(k);
            sb.append(i + 1).append(',');
            sb.append(csvCell(o.optString("subject"))).append(',');
            sb.append(csvCell(o.optString("text"))).append(',');
            for (int k = 0; k < 4; k++) sb.append(csvCell(os[k] == null ? "" : os[k])).append(',');
            sb.append(WrongStore.optLetter(o.optInt("answer", -1))).append(',');
            sb.append(WrongStore.optLetter(o.optInt("wrong", -1))).append(',');
            sb.append(o.optInt("count", 1)).append(',');
            sb.append(csvCell(o.optString("last"))).append('\n');
        }
        return sb.toString();
    }

    private static String csvCell(String s) {
        if (s == null) s = "";
        s = s.replace("\"", "\"\"");
        return "\"" + s + "\"";
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
