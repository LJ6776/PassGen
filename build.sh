#!/usr/bin/env bash
# build.sh — 不使用 Gradle 的 Android APK 构建管线（aapt2 -> javac -> d8 -> 打包/对齐 -> apksigner）
#
# 用法：
#   bash build.sh                 # 构建当前目录工程 -> output/PassGen.apk
#   PROJECT_ROOT=/tmp/probe bash build.sh   # 构建其它根目录下的同构工程（供 tools/probe_build.sh 复用）
#
# 工程约定（app/src/main/...）：
#   AndroidManifest.xml / res/ / java/io/dsh/passgen/*.java
#   包名 io.dsh.passgen，minSdk 21，compile/target 34，versionCode 1，versionName 1.2
#
# 依赖：/opt/android-sdk（build-tools 34.0.0 + platforms/android-34），由 tools/setup_toolchain.sh 安装。
#   aapt2/zipalign 为 x86_64 ELF，/opt/android-sdk/bin/ 下的 qemu 封装会被优先使用。
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="${PROJECT_ROOT:-$SCRIPT_DIR}"
SDK="${ANDROID_SDK_ROOT:-/opt/android-sdk}"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="${ANDROID_JAR:-$SDK/platforms/android-34/android.jar}"
KS="${KEYSTORE:-$ROOT/keystore/dsh-release.jks}"
JKS_ALIAS="dsh"
JKS_PASS="dsh-passgen"

MANIFEST="$ROOT/app/src/main/AndroidManifest.xml"
RES_DIR="$ROOT/app/src/main/res"
JAVA_DIR="$ROOT/app/src/main/java"

BUILD="$ROOT/build"
OUT="$ROOT/output"
APK="$OUT/PassGen.apk"

MIN_SDK=21
TARGET_SDK=34
VERSION_CODE=29
VERSION_NAME="5.5"

START_TS=$(date +%s)
log()  { printf '\n\033[1;36m[%s +%ss] %s\033[0m\n' "$(date +%H:%M:%S)" "$(( $(date +%s) - START_TS ))" "$*"; }
info() { printf '    %s\n' "$*"; }
warn() { printf '\033[1;33m    [warn] %s\033[0m\n' "$*"; }
die()  { printf '\n\033[1;31m[BUILD FAILED] %s\033[0m\n' "$*" >&2; exit 1; }
trap 'printf "\n\033[1;31m[ERROR] 第 %s 行失败: %s\033[0m\n" "$LINENO" "$BASH_COMMAND" >&2' ERR

# ------------------------------------------------------------------ 工具定位
if [ -x "$SDK/bin/aapt2" ]; then AAPT2="$SDK/bin/aapt2"; else AAPT2="$BT/aapt2"; fi
if [ -x "$SDK/bin/zipalign" ]; then ZIPALIGN="$SDK/bin/zipalign"; else ZIPALIGN="$BT/zipalign"; fi
D8_JAR="$BT/lib/d8.jar"
APKSIGNER_JAR="$BT/lib/apksigner.jar"
export PATH="$SDK/bin:$PATH"

# ------------------------------------------------------------------ 0. 环境检查
log "0/8 环境检查"
info "工程根目录: $ROOT"
info "SDK: $SDK"
for f in "$AAPT2" "$D8_JAR" "$APKSIGNER_JAR" "$ANDROID_JAR"; do
  [ -e "$f" ] || die "缺少工具/文件: $f（先运行 tools/setup_toolchain.sh）"
done
for c in java javac python3; do command -v "$c" >/dev/null || die "缺少命令: $c"; done
[ -f "$MANIFEST" ] || die "缺少 AndroidManifest.xml: $MANIFEST"
[ -d "$RES_DIR" ] || die "缺少 res 目录: $RES_DIR"
[ -d "$JAVA_DIR" ] || die "缺少 java 目录: $JAVA_DIR"
info "aapt2: $("$AAPT2" version 2>&1 | tail -1)"
info "java: $(java -version 2>&1 | head -1)"

# ------------------------------------------------------------------ 1. 清理
log "1/8 清理 build/ 与旧产物"
rm -rf "$BUILD" "$APK"
mkdir -p "$BUILD/res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$OUT"

# ------------------------------------------------------------------ 2. keystore
log "2/8 检查签名密钥"
if [ -f "$KS" ]; then
  info "已存在: $KS"
else
  mkdir -p "$(dirname "$KS")"
  keytool -genkeypair -keystore "$KS" -alias "$JKS_ALIAS" -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass "$JKS_PASS" -keypass "$JKS_PASS" \
    -dname "CN=DSH PassGen, OU=DSH, O=DSH, L=Beijing, ST=Beijing, C=CN" \
    || die "keytool 生成密钥失败"
  info "已生成: $KS (alias=$JKS_ALIAS)"
fi

# ------------------------------------------------------------------ 3. aapt2 compile
log "3/8 aapt2 compile 资源"
"$AAPT2" compile --dir "$RES_DIR" -o "$BUILD/res.zip"
info "res.zip: $(du -h "$BUILD/res.zip" | cut -f1)"

# ------------------------------------------------------------------ 4. aapt2 link
log "4/8 aapt2 link 生成 base.apk + R.java"
"$AAPT2" link \
  -o "$BUILD/base.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$MANIFEST" \
  "$BUILD/res.zip" \
  --java "$BUILD/gen" \
  --min-sdk-version "$MIN_SDK" \
  --target-sdk-version "$TARGET_SDK" \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME"
info "base.apk: $(du -h "$BUILD/base.apk" | cut -f1)"
info "生成的 R.java: $(find "$BUILD/gen" -name '*.java' | wc -l) 个"

# ------------------------------------------------------------------ 5. javac
log "5/8 javac 编译 Java 源码（含 R.java）"
: >"$BUILD/sources.txt"
find "$JAVA_DIR" -name '*.java' >>"$BUILD/sources.txt"
find "$BUILD/gen" -name '*.java' >>"$BUILD/sources.txt"
[ -s "$BUILD/sources.txt" ] || die "没有找到 .java 源码: $JAVA_DIR"
info "源文件 $(wc -l <"$BUILD/sources.txt") 个"
javac --release 11 -encoding UTF-8 -nowarn \
  -classpath "$ANDROID_JAR" \
  -d "$BUILD/classes" \
  @"$BUILD/sources.txt"
info "class 文件: $(find "$BUILD/classes" -name '*.class' | wc -l) 个"

# ------------------------------------------------------------------ 6. d8
log "6/8 d8 dex（--min-api $MIN_SDK）"
mapfile -t CLASS_FILES < <(find "$BUILD/classes" -name '*.class' -print)
[ "${#CLASS_FILES[@]}" -gt 0 ] || die "javac 没有产出 .class"
java -cp "$D8_JAR" com.android.tools.r8.D8 \
  --min-api "$MIN_SDK" --lib "$ANDROID_JAR" --output "$BUILD/dex" "${CLASS_FILES[@]}"
[ -f "$BUILD/dex/classes.dex" ] || die "d8 没有产出 classes.dex"
info "classes.dex: $(du -h "$BUILD/dex/classes.dex" | cut -f1)"

# 把 classes.dex 以“无压缩(STORE)”方式写入 APK 根目录（python zipfile，行为确定）
log "   打包 classes.dex 进 base.apk（STORE）"
python3 - "$BUILD/base.apk" "$BUILD/dex/classes.dex" "$BUILD/with-dex.apk" <<'PY'
import sys, zipfile
base, dex, out = sys.argv[1], sys.argv[2], sys.argv[3]
with zipfile.ZipFile(base) as zin, zipfile.ZipFile(out, "w") as zout:
    for item in zin.infolist():
        if item.filename == "classes.dex":
            continue
        data = zin.read(item.filename)
        info = zipfile.ZipInfo(item.filename, item.date_time)
        info.compress_type = item.compress_type
        info.external_attr = item.external_attr
        info.create_system = item.create_system
        zout.writestr(info, data)
    with open(dex, "rb") as f:
        data = f.read()
    info = zipfile.ZipInfo("classes.dex", (1980, 1, 1, 0, 0, 0))
    info.compress_type = zipfile.ZIP_STORED
    info.external_attr = 0o644 << 16
    zout.writestr(info, data)
PY
info "with-dex.apk: $(du -h "$BUILD/with-dex.apk" | cut -f1)"

# ------------------------------------------------------------------ 7. zipalign
log "7/8 zipalign 4 字节对齐"
if "$ZIPALIGN" -f -p 4 "$BUILD/with-dex.apk" "$BUILD/aligned.apk" 2>"$BUILD/zipalign.err"; then
  info "aligned.apk: $(du -h "$BUILD/aligned.apk" | cut -f1)"
else
  warn "zipalign 失败，退化为 python 对齐：$(head -2 "$BUILD/zipalign.err" | tr '\n' ' ')"
  python3 "$SCRIPT_DIR/tools/align_apk.py" "$BUILD/with-dex.apk" "$BUILD/aligned.apk" \
    || die "python 对齐也失败"
  info "aligned.apk(python): $(du -h "$BUILD/aligned.apk" | cut -f1)"
fi

# ------------------------------------------------------------------ 8. 签名 + 校验
log "8/8 apksigner 签名并校验"
java -jar "$APKSIGNER_JAR" sign \
  --ks "$KS" \
  --ks-key-alias "$JKS_ALIAS" \
  --ks-pass "pass:$JKS_PASS" \
  --key-pass "pass:$JKS_PASS" \
  --out "$APK" \
  "$BUILD/aligned.apk"
[ -f "$APK" ] || die "未生成 $APK"
info "APK: $APK ($(du -h "$APK" | cut -f1))"
info "sha256: $(sha256sum "$APK" | cut -d' ' -f1)"

log "校验 apksigner verify --print-certs"
java -jar "$APKSIGNER_JAR" verify --verbose --print-certs "$APK" || die "apksigner verify 失败（签名无效）"

log "校验 aapt2 dump badging"
"$AAPT2" dump badging "$APK" | sed -n '1,6p'
if [ "$ROOT" = "$SCRIPT_DIR" ]; then
  "$AAPT2" dump badging "$APK" | grep -q "^package: name='io.dsh.passgen'" \
    || die "badging 包名不是 io.dsh.passgen"
fi
"$AAPT2" dump badging "$APK" | grep -q "sdkVersion:'21'" || warn "badging 未显示 sdkVersion 21（请检查）"

printf '\n\033[1;32m================ BUILD SUCCESS ================\033[0m\n'
info "输出: $APK"
info "总耗时: $(( $(date +%s) - START_TS ))s"
printf '\033[1;32m===============================================\033[0m\n'
