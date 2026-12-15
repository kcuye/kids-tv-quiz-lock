#!/bin/bash
# 编译「答题看电视」APK（包名 com.ts.launcher，HOME 自启方案）
# 用法：把 ANDROID_SDK 指向你的 Android SDK 目录后运行 ./build.sh
set -e
cd "$(dirname "$0")"

: "${ANDROID_SDK:?请先设置 ANDROID_SDK 环境变量，例如 export ANDROID_SDK=/path/to/android-sdk}"
: "${JAVA_HOME:?请先设置 JAVA_HOME}"

export PATH="$JAVA_HOME/bin:$PATH"
BT=$(ls -d "$ANDROID_SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -1)
BT=${BT%/}
PLATFORM="$ANDROID_SDK/platforms/android-28/android.jar"
SRC=src/com/ts/launcher
OUT=build

echo "build-tools: $BT"
echo "platform:    $PLATFORM"

[ -f "$PLATFORM" ] || { echo "缺少 android-28 platform，请在 SDK Manager 安装"; exit 1; }

echo "=== 0. 清理 ==="
rm -rf "$OUT" && mkdir -p "$OUT/obj" "$OUT/dex"

echo "=== 1. javac ==="
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$PLATFORM" \
  -d "$OUT/obj" "$SRC"/*.java 2>&1 | grep -v "bootstrap class path" | head -40 || true
echo "class 数: $(find "$OUT/obj" -name '*.class' | wc -l)"

echo "=== 2. d8 ==="
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --lib "$PLATFORM" --min-api 21 \
  --output "$OUT/dex" $(find "$OUT/obj" -name '*.class' | tr '\n' ' ') 2>&1 | head -20

echo "=== 3. aapt package ==="
"$BT/aapt.exe" package -f -M AndroidManifest.xml -S res -I "$PLATFORM" -F "$OUT/base.apk"

echo "=== 4. 注入 dex ==="
python3 - "$OUT" <<'PY'
import zipfile, os, sys
out = sys.argv[1]
zin = zipfile.ZipFile(os.path.join(out, 'base.apk'), 'r')
zout = zipfile.ZipFile(os.path.join(out, 'unsigned.apk'), 'w', zipfile.ZIP_DEFLATED)
for i in zin.infolist():
    zout.writestr(i, zin.read(i.filename))
zout.write(os.path.join(out, 'dex', 'classes.dex'), 'classes.dex')
zout.close(); zin.close()
PY

echo "=== 5. zipalign ==="
"$BT/zipalign.exe" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "=== 6. 签名 ==="
# 仓库不含 keystore（安全起见）。请自备 debug.keystore 放在项目根目录，
# 或设置 KS 指向你的 keystore。默认口令 android/android。
KS=${KS:-debug.keystore}
[ -f "$KS" ] || { echo "缺少签名文件 $KS；请自备或设置 KS 环境变量"; exit 1; }
java -cp "$BT/lib/apksigner.jar" com.android.apksigner.ApkSignerTool sign \
  --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT/kidslock.apk" "$OUT/aligned.apk" 2>&1 | head -10

echo "=== DONE: $OUT/kidslock.apk ==="
