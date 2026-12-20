# 答题看电视（Kids TV Quiz Lock）

一套面向小米 / 红米电视（Android 9）的**软约束**工具：开机后先答对 5 道五年级课内题才能看电视，看满 20 分钟再次答题。全程**无需 Root、不改系统分区**。

配套文档：
- 📦 **预编译安装包**：[`releases/kidslock_home.apk`](releases/kidslock_home.apk)（已编译签名，可直接安装）
- 🔧 **初次安装方法**：[`初次安装方法.md`](初次安装方法.md)（从零部署五步走，推荐先看这个）
- 📖 **完整技术手册**：[`答题看电视-完整方案手册.html`](答题看电视-完整方案手册.html)（原理、日志、排障）

## 功能

- 开机 / 重启 / 待机恢复自动进入答题界面（利用固件对 `com.ts.launcher` 包名的 HOME 白名单）
- 1000 道题随机抽取，答对 5 题放行；答错显示正确答案与解题思路并倒计时 30 秒
- 连续答错 3 题重置进度
- 20 分钟循环答题（RTC 精确闹钟，待机可唤醒）
- 按场景放行：看直播中途答完回原播放界面；开机答完回桌面
- 拦截返回 / Home / 最近任务键，答题期间无法绕过
- 遥控器方向键自管理高亮，防止误选
- 错题本 + 局域网 HTTP 导出（`:8765`，含 CSV / JSON / 清空）
- 家长模式：错题页输入 9 位密码可免答题本次观看，重启 / 关机 / 待机后失效
- 开机答题去重：避免因多条自启链路叠加而"答两次"
- **待机唤醒必回答题（v6）**：关机/待机后再开机一定重新弹出答题，答题中唤醒则保留当前题目与进度
- **今日亮屏时长图表（v7）**：错题页顶部内嵌当日亮屏时段柱状图（纯内联 SVG，离线可用），数据由电视本地常驻记录，每天自动重置；另有 `GET /screentime.json` 接口
- **历史时段导入（v8）**：`POST /import?token=kidslock-import-2026` 可补录统计启用前的亮灭屏记录，按开始时间去重
- **覆盖重建（v9）**：`POST /rebuild?token=kidslock-import-2026` 覆盖重建某天全部时段，用于纠正错误导入；统计只录取有日志依据的真实时段，规避开机 NTP 时钟跳变（13:07→14:53 实为同一时刻）导致的虚增

## 目录结构

```
.
├── AndroidManifest.xml          # 包名 com.ts.launcher，HOME intent-filter
├── src/com/ts/launcher/*.java   # 全部 Java 源码
├── res/                         # 无障碍 / 输入法配置字符串
├── gen_questions.py             # 1000 题题库生成脚本
├── build.sh                     # 可移植编译脚本（需自备 Android SDK 与 keystore）
├── releases/kidslock_home.apk   # 已编译签名的安装包（可直接装）
├── 初次安装方法.md               # 从零部署五步走
├── 答题看电视-完整方案手册.html  # 完整设计与排障手册
└── .gitignore
```

## 编译

需要：JDK、Android SDK（含 android-28 platform 与 build-tools 30.0.3）、一个 `debug.keystore`（仓库**不含**签名文件）。

```bash
export ANDROID_SDK=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk
# 自备 debug.keystore 放到项目根目录，或用 KS= 指定
./build.sh
```

产物在 `build/kidslock.apk`。

## 安装与设为 HOME

不想自己编译？直接用仓库里的 `releases/kidslock_home.apk`，按 [`初次安装方法.md`](初次安装方法.md) 五步走完即可（连接安装 → 设为 HOME → 授予两权限 → 启用无障碍 → 验证重启）。

自己编译后安装：

```bash
adb connect 电视IP:5555
adb install -r build/kidslock.apk
adb shell cmd package set-home-activity --user 0 com.ts.launcher/com.ts.launcher.MainActivity
```

详细部署、验证与排障步骤见 [`初次安装方法.md`](初次安装方法.md) 和 HTML 手册。

## ⚠️ 安全提示

本项目为公开仓库，源码中包含如下**硬编码的演示配置**，请勿在生产环境直接使用：

- `WrongHttpService.java` 中的 `PARENT_PIN`（家长模式密码常量）——任何人阅读源码即可得知
- 手册中的内网 IP 与测试命令

若要正式使用，建议把密码移到构建期注入的配置文件或环境变量，并限制错题导出服务仅监听内网。项目刻意不使用 Root，也不修改系统分区，所有能力均通过公开的 Android API 与电视固件已有的 HOME 白名单实现。

## 许可

仅供个人学习与家庭使用。
