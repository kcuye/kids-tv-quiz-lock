package com.ts.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.Color;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** 答题解锁：开机自启，答对 N 道五年级课内题后放行进入桌面。软约束定位。 */
public class MainActivity extends Activity {

    private static final int PASS_COUNT = 5;   // 需答对题数
    private static final long WATCH_INTERVAL_MS = 20 * 60 * 1000; // 看电视 20 分钟后重新答题
    private static final int ALARM_REQUEST_CODE = 1001;
    private static final String ACTION_TIME_UP = "com.ts.launcher.TIME_UP";
    private static final int BTN_TEXT_SIZE = 26;
    static boolean sUnlocked = false;          // 本次开机是否已解锁（重启后重置）
    static boolean sActivityVisible = false;   // 答题界面是否在前台（供守护服务判断）
    private static final long PULL_BACK_DELAY = 600; // 被切走后拉回延迟(ms)
    private static final int MAX_CONSECUTIVE_WRONG = 3; // 连续答错这么多次则重置进度
    private static final long WRONG_PAUSE_MS = 30 * 1000; // 答错后学习正确答案的停留时间

    private static MainActivity sInstance = null;          // 供家长模式开启后立即放行
    private String quizSource = TimerReceiver.SOURCE_BOOT; // boot=开机/重启/待机答题；timer=看满20分钟答题
    private String resumePkg = null;                       // 定时答题前正在播放的应用包名
    private String resumeCls = null;                       // 定时答题前正在播放的 Activity 类名
    private boolean needsRebuild = false;                  // 待机唤醒时若此前已解锁，需重建题目

    private TextView tvProgress, tvSubject, tvQuestion, tvFeedback;
    private LinearLayout optionsBox;
    private Button[] optButtons;
    private String[] optLabels;      // 选项原始文字（用于焦点样式切换）
    private int wrongPos = -1;       // 答错的选项下标（-1 表示无）
    private int highlightIdx = 0;    // 当前遥控器选中的选项下标（自管理，不依赖系统焦点）
    private int idx = 0;
    private int correct = 0;
    private int selected = -1;
    private int consecutiveWrong = 0;   // 连续答错次数（答对清零）
    private boolean waitingWrong = false; // 答错后处于"学习正确答案"等待期，屏蔽输入
    private android.os.Handler waitHandler = new android.os.Handler();
    private Runnable countdownRunnable = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sInstance = this;
        Intent in = getIntent();
        applyIntent(in);

        // ★v6★ 开机/待机唤醒：即使进程内 sUnlocked 残留 true，也必须以答题界面启动。
        // 这是「待机后答题消失」的直接根因：系统按 HOME 拉起本 Activity 时无 extra，
        // 旧代码看到 sUnlocked=true 就 launchRealHome() 跳桌面了。
        boolean forced = in != null && in.getBooleanExtra(TimerReceiver.EXTRA_FORCE_RESET, false);
        if (forced) {
            sUnlocked = false;
            StateStore.clearParentMode(this);
            StateStore.clearScreenOff(this);
            needsRebuild = false;
        } else {
            // 广播未送达时的兜底：若记录到一次足够长的熄屏，视为待机唤醒
            long offAt = StateStore.getScreenOffAt(this);
            if (offAt > 0 && System.currentTimeMillis() - offAt >= 2000) {
                sUnlocked = false;
                StateStore.clearParentMode(this);
                StateStore.clearScreenOff(this);
                cancelNextQuiz(this);
                needsRebuild = false;
            }
        }

        // 本次开机已解锁且不是唤醒事件，才直接放行到真桌面（避免按 Home 重复答题）
        if (sUnlocked) { launchRealHome(); finish(); return; }
        cancelNextQuiz(this);   // 进入答题阶段，取消上次放行时设的 20 分钟闹钟
        buildQuiz();
        setContentView(buildUI());
        renderQuestion();
        setTaskId(getTaskId());
        // 启动守护服务（被 Home/最近任务切走时兜底拉回）
        try { startService(new Intent(this, GuardService.class)); } catch (Exception ignore) { }
    }

    /**
     * ★v6★ 开机/待机唤醒时无条件解除放行状态。
     * 若当时正在答题（未解锁），保留当前题目和进度，只把界面置顶；
     * 若当时已解锁在看电视，标记 needsRebuild，收到唤醒 Intent 后重新抽题。
     */
    static void resetForNewSession(Context c) {
        boolean wasUnlocked = sUnlocked;
        sUnlocked = false;
        sActivityVisible = false;
        if (wasUnlocked && sInstance != null) sInstance.needsRebuild = true;
        StateStore.clearParentMode(c);
        cancelNextQuiz(c);
    }

    /**
     * 解析启动来源与"答题前原播放界面"。
     * 关键：只有显式携带 EXTRA_SOURCE 的 Intent 才代表一次新答题请求；
     * GuardService/无障碍服务用无 extra 的 Intent 把界面拉回前台，
     * 绝不能据此把来源重置为 boot、更不能清空 resumePkg（否则答完误回桌面）。
     */
    private void applyIntent(Intent intent) {
        if (intent == null) return;
        String src = intent.getStringExtra(TimerReceiver.EXTRA_SOURCE);
        if (src == null || src.trim().isEmpty()) return; // 拉回前台，保留现有状态
        quizSource = src;
        if (TimerReceiver.SOURCE_TIMER.equals(quizSource)) {
            String pkg = intent.getStringExtra(TimerReceiver.EXTRA_RESUME_PKG);
            String cls = intent.getStringExtra(TimerReceiver.EXTRA_RESUME_CLS);
            resumePkg = (pkg == null || pkg.trim().isEmpty()) ? null : pkg;
            resumeCls = cls;
        } else {
            resumePkg = null;
            resumeCls = null;
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        boolean forced = intent != null && intent.getBooleanExtra(TimerReceiver.EXTRA_FORCE_RESET, false);
        String src = intent == null ? null : intent.getStringExtra(TimerReceiver.EXTRA_SOURCE);

        // ★v6★ 开机/待机唤醒：先重置状态，再决定是否重建题目。
        // 已解锁→重建题目；正在答题→保留题目和进度，只确保置顶。
        if (forced && TimerReceiver.SOURCE_BOOT.equals(src)) {
            sUnlocked = false;
            StateStore.clearParentMode(this);
            StateStore.clearScreenOff(this);
            cancelNextQuiz(this);
            if (current == null || needsRebuild) {
                buildQuiz();
                renderQuestion();
                needsRebuild = false;
            }
            bringToFront();
            return;
        }

        // 只有携带来源 extra 才是新一次答题；无 extra 的拉回前台不重建题目、不清状态
        if (src == null || src.trim().isEmpty()) return;
        // ★幂等去重★：开机时「系统按 HOME 自动拉起」+「BootReceiver 补拉」会在几秒内
        // 连续到达两个带 boot extra 的启动；定时时 TimerReceiver 也可能重复拉起。
        // 若当前正在答题(未解锁且已有题目)且来源没变，则这次是重复启动，绝不重新抽题，
        // 否则用户刚答的题目会被换掉，表现为「开机后答了两次」。
        if (!sUnlocked && current != null && src.equals(quizSource)) {
            android.util.Log.i("KidsLock", "onNewIntent: duplicate start ignored (source=" + src + ")");
            return;
        }
        applyIntent(intent);
        // 真正的新一轮答题：重新抽题计数
        if (!sUnlocked && current != null) {
            buildQuiz();
            renderQuestion();
        }
    }

    /** 答题界面是否正处于「进行中」（供 BootReceiver 判断是否还需补拉） */
    static boolean isQuizActive() {
        return sInstance != null && !sUnlocked && sInstance.current != null;
    }

    @Override
    protected void onResume() {
        super.onResume();
        sActivityVisible = true;
    }

    @Override
    protected void onPause() {
        super.onPause();
        sActivityVisible = false;
        // 未解锁时被切到后台，延迟拉回自己（放行跳转除外）
        if (!sUnlocked) schedulePullBack();
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        // 用户主动离开（按 Home / 最近任务）时触发，未解锁则拉回
        if (!sUnlocked) schedulePullBack();
    }

    @Override
    protected void onDestroy() {
        if (sInstance == this) sInstance = null;
        sActivityVisible = false;
        if (countdownRunnable != null) { waitHandler.removeCallbacks(countdownRunnable); countdownRunnable = null; }
        super.onDestroy();
    }

    /** 延迟把自己重新拉到前台 */
    private void schedulePullBack() {
        new android.os.Handler().postDelayed(new Runnable() {
            public void run() {
                if (sUnlocked) return;
                bringToFront();
            }
        }, PULL_BACK_DELAY);
    }

    /** 把答题界面拉回前台：startActivity + moveTaskToFront 双管齐下 */
    static void bringToFront() { bringToFront(null); }

    /** 带原始 Intent 拉回前台，保留来源与返回目标 extra */
    static void bringToFront(Intent seed) {
        Context c = AppCtx.get();
        // 若答题界面已在前台且未解锁，无需重复 startActivity（避免开机时刷屏式重复启动）
        if (sActivityVisible && !sUnlocked) {
            try {
                android.app.ActivityManager am = (android.app.ActivityManager)
                        c.getSystemService(Context.ACTIVITY_SERVICE);
                am.moveTaskToFront(getTaskIdSafe(), 0);
            } catch (Exception ignore) { }
            return;
        }
        try {
            Intent i;
            if (seed != null) {
                i = new Intent(seed);
                i.setClass(c, MainActivity.class);
            } else {
                i = new Intent(c, MainActivity.class);
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            c.startActivity(i);
        } catch (Exception ignore) { }
        // moveTaskToFront：把本应用 task 强制移到前台（比 startActivity 更可靠）
        try {
            android.app.ActivityManager am = (android.app.ActivityManager)
                    c.getSystemService(Context.ACTIVITY_SERVICE);
            am.moveTaskToFront(getTaskIdSafe(), 0);
        } catch (Exception ignore) { }
    }

    private static int taskId = -1;
    static void setTaskId(int id) { taskId = id; }
    private static int getTaskIdSafe() {
        if (taskId > 0) return taskId;
        return 0; // 0 表示当前调用方的 task（服务无 task，回退靠 startActivity）
    }

    /** 初始化答题状态：每次从 1000 题题库随机抽未做过的题，答错换题，累计答对 PASS_COUNT 题放行 */
    private void buildQuiz() {
        asked = new ArrayList<>();
        consecutiveWrong = 0;
        waitingWrong = false;
        needsRebuild = false;
    }
    private List<String> asked;

    private View buildUI() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#1B1B1B"));
        int pad = 60;
        root.setPadding(pad, 40, pad, 40);

        tvProgress = new TextView(this);
        tvProgress.setTextColor(Color.parseColor("#FFD54F"));
        tvProgress.setTextSize(24);
        tvProgress.setTypeface(Typeface.DEFAULT, Typeface.BOLD);

        tvSubject = new TextView(this);
        tvSubject.setTextColor(Color.parseColor("#4FC3F7"));
        tvSubject.setTextSize(22);
        tvSubject.setPadding(0, 24, 0, 8);

        tvQuestion = new TextView(this);
        tvQuestion.setTextColor(Color.WHITE);
        tvQuestion.setTextSize(34);
        tvQuestion.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tvQuestion.setPadding(0, 8, 0, 30);

        optionsBox = new LinearLayout(this);
        optionsBox.setOrientation(LinearLayout.VERTICAL);

        tvFeedback = new TextView(this);
        tvFeedback.setTextColor(Color.parseColor("#FF8A80"));
        tvFeedback.setTextSize(22);
        tvFeedback.setPadding(0, 24, 0, 10);

        root.addView(tvProgress);
        root.addView(tvSubject);
        root.addView(tvQuestion);
        root.addView(optionsBox);
        root.addView(tvFeedback);
        scroll.addView(root);
        return scroll;
    }

    private Questions.Q current;

    private void renderQuestion() {
        if (correct >= PASS_COUNT) { grantAccess(); return; }
        // 从题库里挑一道没做过的题
        List<Questions.Q> pool = new ArrayList<>();
        for (Questions.Q q : Questions.ALL) if (!asked.contains(q.text)) pool.add(q);
        if (pool.isEmpty()) { asked.clear(); for (Questions.Q q : Questions.ALL) pool.add(q); }
        current = pool.get(new Random().nextInt(pool.size()));
        asked.add(current.text);
        idx++;
        tvProgress.setText("已答对 " + correct + " / " + PASS_COUNT + " 题（答对 " + PASS_COUNT + " 题即可看电视）");
        tvSubject.setText("【" + current.subject + "】");
        tvQuestion.setText(current.text);
        tvFeedback.setText("");
        selected = -1;
        wrongPos = -1;
        waitingWrong = false;
        highlightIdx = 0;                 // 默认选中第一个选项
        optionsBox.removeAllViews();
        optButtons = new Button[current.opts.length];
        optLabels = new String[current.opts.length];
        for (int i = 0; i < current.opts.length; i++) {
            final int pos = i;
            Button b = new Button(this);
            String label = (char)('A' + i) + ".  " + current.opts[i];
            optLabels[i] = label;
            b.setText(label);
            b.setTextSize(BTN_TEXT_SIZE);
            b.setAllCaps(false);
            b.setTag(i);
            b.setFocusable(false);        // 禁用系统焦点，完全由 App 自管理高亮
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { choose(pos); }
            });
            optButtons[i] = b;
            optionsBox.addView(b);
        }
        refreshOptions();
    }

    /** 刷新所有选项的高亮样式 */
    private void refreshOptions() {
        for (int i = 0; i < optButtons.length; i++) {
            applyOptionStyle(optButtons[i], i, i == highlightIdx);
        }
    }

    /** 选项样式：正确答案=绿底；答错=红底；聚焦=亮黄底黑字+▶；普通=深灰底白字 */
    private void applyOptionStyle(Button b, int pos, boolean focused) {
        if (waitingWrong && current != null && pos == current.answer) {
            // 答错等待期：把正确答案显著地标绿
            b.setBackgroundColor(Color.parseColor("#2E7D32"));
            b.setTextColor(Color.WHITE);
            b.setText("✓  " + optLabels[pos]);
            b.setTextSize(BTN_TEXT_SIZE + 2);
            b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        } else if (pos == wrongPos) {
            b.setBackgroundColor(Color.parseColor("#C62828"));
            b.setTextColor(Color.WHITE);
            b.setText(optLabels[pos]);
        } else if (focused) {
            b.setBackgroundColor(Color.parseColor("#FFD54F"));
            b.setTextColor(Color.BLACK);
            b.setText("▶  " + optLabels[pos]);
            b.setTextSize(BTN_TEXT_SIZE + 2);
            b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        } else {
            b.setBackgroundColor(Color.parseColor("#353535"));
            b.setTextColor(Color.WHITE);
            b.setText(optLabels[pos]);
            b.setTextSize(BTN_TEXT_SIZE);
            b.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
        }
    }

    private void choose(int pos) {
        if (current == null || waitingWrong) return; // 等待期屏蔽一切选择
        if (pos == current.answer) {
            consecutiveWrong = 0;              // 答对则连续错误清零
            correct++;
            tvFeedback.setTextColor(Color.parseColor("#81C784"));
            tvFeedback.setText("✓ 答对了！再答对 " + Math.max(0, PASS_COUNT - correct) + " 题就能看电视");
            for (Button b : optButtons) b.setEnabled(false);
            nextAfterDelay(1000);
        } else {
            // 记录错题到错题库（局域网 HTTP 页面可导出）
            WrongStore.addWrong(getApplicationContext(), current, pos);
            consecutiveWrong++;

            // 连续答错达到阈值：重置答题进度
            boolean reset = false;
            if (consecutiveWrong >= MAX_CONSECUTIVE_WRONG) {
                reset = true;
                correct = 0;
                consecutiveWrong = 0;
                // 立即刷新进度显示，避免等待期内仍显示旧进度
                tvProgress.setText("已答对 " + correct + " / " + PASS_COUNT + " 题（答对 " + PASS_COUNT + " 题即可看电视）");
            }

            selected = pos;
            wrongPos = pos;
            waitingWrong = true;               // 进入等待期，屏蔽输入
            highlightIdx = -1;                 // 等待期去掉焦点黄框，只保留绿(正确)/红(错选)
            for (Button b : optButtons) b.setEnabled(false);

            // 正确答案文字
            String rightLetter = String.valueOf((char)('A' + current.answer));
            String rightText = (current.answer >= 0 && current.answer < current.opts.length)
                    ? current.opts[current.answer] : "";
            // 解题思路
            String explain = (current.explain == null || current.explain.length() == 0)
                    ? "正确答案是 " + rightLetter + "。" + rightText
                    : current.explain;

            String head = (reset ? "✗ 连续答错 3 题，进度已重置为 0！\n" : "✗ 答错了（连续 " + consecutiveWrong + "/3）\n")
                    + "正确答案：" + rightLetter + ". " + rightText + "\n"
                    + "💡 思路：" + explain;
            tvFeedback.setTextColor(Color.parseColor("#FFD54F"));
            refreshOptions();                  // 刷新：正确答案标绿、错误项标红
            startWrongCountdown(head);
        }
    }

    /** 答错后显示正确答案与思路，并倒计时 30 秒自动进入下一题 */
    private void startWrongCountdown(final String head) {
        if (countdownRunnable != null) waitHandler.removeCallbacks(countdownRunnable);
        final long deadline = System.currentTimeMillis() + WRONG_PAUSE_MS;
        countdownRunnable = new Runnable() {
            @Override public void run() {
                if (!waitingWrong) return;
                long remain = deadline - System.currentTimeMillis();
                if (remain <= 0) {
                    waitingWrong = false;
                    countdownRunnable = null;
                    renderQuestion();
                    return;
                }
                long sec = (remain + 999) / 1000;
                tvFeedback.setText(head + "\n⏱ " + sec + " 秒后进入下一题…");
                waitHandler.postDelayed(this, 200);
            }
        };
        waitHandler.post(countdownRunnable);
    }

    /** 延迟指定毫秒进入下一题或放行 */
    private void nextAfterDelay(long delayMs) {
        tvQuestion.postDelayed(new Runnable() {
            public void run() {
                if (correct >= PASS_COUNT) grantAccess();
                else renderQuestion();
            }
        }, delayMs);
    }

    /** 放行：标记已解锁，显式拉起 MIUI 真桌面并结束自己 */
    private void grantAccess() {
        sUnlocked = true;
        sActivityVisible = false;
        // 解锁后停止守护服务，改由 20 分钟闹钟计时
        try { stopService(new Intent(this, GuardService.class)); } catch (Exception ignore) { }
        // 家长模式下本次观看不再答题；否则看满 20 分钟后自动重新弹出答题界面
        if (!StateStore.isParentMode(this)) scheduleNextQuiz(this);
        Toast.makeText(this, "答题完成，可以看电视啦！", Toast.LENGTH_LONG).show();
        // 定时答题：回到被中断的播放界面；开机/重启/待机答题：回桌面
        if (!goBackToPreviousApp()) launchRealHome();
        finish();
    }

    /** 定时答题结束后尝试恢复原播放界面，成功返回 true；开机/重启/待机答题(source=boot)不恢复，回桌面 */
    private boolean goBackToPreviousApp() {
        android.util.Log.i("KidsLock", "goBackToPreviousApp: source=" + quizSource + " pkg=" + resumePkg + " cls=" + resumeCls);
        if (!TimerReceiver.SOURCE_TIMER.equals(quizSource) || resumePkg == null || resumePkg.trim().isEmpty()) {
            return false;
        }
        android.content.ComponentName cn = resolveResumableComponent(resumePkg, resumeCls);
        if (cn == null) return false;
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.setComponent(cn);
            // SINGLE_TOP + RESET_TASK_IF_NEEDED：若原播放 Activity 仍在后台任务里，
            // 直接把该任务切回前台（保留当前频道/播放进度），而不是新建实例从头播。
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
            android.util.Log.i("KidsLock", "resume live app -> " + cn.flattenToString());
            return true;
        } catch (Throwable t) {
            android.util.Log.w("KidsLock", "resume live app failed: " + t);
            return false;
        }
    }

    /**
     * 解析"答题前正在播放的应用"里可恢复的 Activity：
     * 1) 无障碍记录的类名（若仍是有效 Activity）；兼容 .XxxActivity 相对写法；
     * 2) 查该包所有 MAIN Activity（直播 PlayActivity 有 MAIN+DEFAULT 但无 LAUNCHER，
     *    getLaunchIntentForPackage 会返回 null，必须显式解析）；优先名字含 Play/Live 的；
     * 3) 退而求其次用系统启动入口。
     */
    private android.content.ComponentName resolveResumableComponent(String pkg, String cls) {
        PackageManager pm = getPackageManager();
        if (cls != null && !cls.trim().isEmpty()) {
            String[] candidates = new String[]{cls, cls.startsWith(".") ? pkg + cls : null};
            for (String c : candidates) {
                if (c == null) continue;
                try {
                    android.content.ComponentName cn = new android.content.ComponentName(pkg, c);
                    android.content.pm.ActivityInfo ai = pm.getActivityInfo(cn, 0);
                    if (ai != null && ai.enabled && ai.exported) return cn;
                } catch (Throwable ignore) { }
            }
        }
        try {
            Intent probe = new Intent(Intent.ACTION_MAIN);
            probe.setPackage(pkg);
            java.util.List<android.content.pm.ResolveInfo> list = pm.queryIntentActivities(probe, 0);
            if (list != null && !list.isEmpty()) {
                android.content.pm.ResolveInfo best = list.get(0);
                for (android.content.pm.ResolveInfo ri : list) {
                    String n = ri.activityInfo.name == null ? "" : ri.activityInfo.name.toLowerCase(Locale.ROOT);
                    if (n.contains("play") || n.contains("live")) { best = ri; break; }
                }
                return new android.content.ComponentName(
                        best.activityInfo.packageName, best.activityInfo.name);
            }
        } catch (Throwable ignore) { }
        try {
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch != null && launch.getComponent() != null) return launch.getComponent();
        } catch (Throwable ignore) { }
        return null; // 无法恢复原播放界面
    }

    /** 家长模式由本地 HTTP 页面开启后调用：立即结束当前答题并停止后续闹钟 */
    static void applyParentMode() {
        MainActivity a = sInstance;
        if (a == null) return;
        a.runOnUiThread(new Runnable() {
            @Override public void run() {
                if (!sUnlocked) a.grantAccess();
            }
        });
    }

    /** 放行后设置闹钟：看满 WATCH_INTERVAL_MS 后由 TimerReceiver 重新弹出答题界面 */
    static void scheduleNextQuiz(Context c) {
        try {
            android.app.AlarmManager am = (android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            android.app.PendingIntent pi = makeTimerPendingIntent(c);
            long triggerAt = System.currentTimeMillis() + WATCH_INTERVAL_MS;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.setExact(android.app.AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (Exception ignore) { }
    }

    /** 取消已设置的答题闹钟（重新进入答题阶段时调用） */
    static void cancelNextQuiz(Context c) {
        try {
            android.app.AlarmManager am = (android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            am.cancel(makeTimerPendingIntent(c));
        } catch (Exception ignore) { }
    }

    private static android.app.PendingIntent makeTimerPendingIntent(Context c) {
        Intent i = new Intent(c, TimerReceiver.class);
        i.setAction(ACTION_TIME_UP);
        return android.app.PendingIntent.getBroadcast(
                c, ALARM_REQUEST_CODE, i, android.app.PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** 显式跳转到 MIUI 电视桌面，避免再次进入本应用 */
    private void launchRealHome() {
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        // MainActivity 是 MainActivityUserMode 的 exported 别名(无 HOME_STATE 权限)，
        // 直接启动带权限的 MainActivityUserMode 会被 signature 权限拒绝，故走别名转发。
        home.setComponent(new android.content.ComponentName(
            "com.mitv.tvhome", "com.mitv.tvhome.MainActivity"));
        try {
            startActivity(home);
        } catch (Exception e) {
            // 显式组件失败则退回隐式 HOME（排除自身category歧义）
            Intent fallback = new Intent(Intent.ACTION_MAIN);
            fallback.addCategory(Intent.CATEGORY_HOME);
            fallback.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(fallback); } catch (Exception ignore) { }
        }
    }

    /** 彻底禁用返回键：覆盖 onBackPressed / onKeyDown / onKeyUp 三条分发路径 */
    @Override
    public void onBackPressed() {
        // 不调用 super，返回键不退出、不放行
    }
    private android.os.Handler keyHandler = new android.os.Handler();
    private int pendingSubmit = -1;   // 延迟提交的选项，-1 表示无
    private static final long CONFIRM_DELAY = 220; // 确认键防抖延迟(ms)

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) return true;
        if (current == null || optButtons == null || optButtons.length == 0) return true;
        if (waitingWrong) return true; // 答错等待期：吞掉所有方向键/确认键，防止跳过学习
        // 方向键：自己移动选中项并刷新高亮；同时取消待提交的确认（防止误触）
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            keyHandler.removeCallbacksAndMessages(null);
            pendingSubmit = -1;
            int delta = (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) ? 1 : -1;
            highlightIdx = (highlightIdx + delta + optButtons.length) % optButtons.length;
            refreshOptions();
            return true;
        }
        // 确认键（OK/中间键/回车）：延迟提交，期间若来方向键则取消
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            final int target = highlightIdx;
            pendingSubmit = target;
            keyHandler.removeCallbacksAndMessages(null);
            keyHandler.postDelayed(new Runnable() {
                public void run() {
                    if (pendingSubmit == target && !sUnlocked && wrongPos < 0) {
                        pendingSubmit = -1;
                        choose(target);
                    }
                }
            }, CONFIRM_DELAY);
            return true;
        }
        return true; // 其他键一律吞掉，防止误触发
    }
    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) return true;
        // 方向键与确认键在 down 已处理，up 吞掉避免副作用
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_UP
                || keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }
}
