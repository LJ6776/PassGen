#!/usr/bin/env bash
# tools/setup_toolchain.sh
# 一次性安装：JDK17 + Android SDK(build-tools 34.0.0 + platform android-34)，
# 并处理 aapt2/zipalign 为 x86_64 ELF 的问题（qemu-user + amd64 sysroot 封装）。
# 幂等：已装好的部分会跳过。需要 root + 联网。用法：bash tools/setup_toolchain.sh
set -euo pipefail

SDK="${ANDROID_SDK_ROOT:-/opt/android-sdk}"
BT_VER="34.0.0"
BT="$SDK/build-tools/$BT_VER"
PLATFORM="$SDK/platforms/android-34"
SYSROOT="/opt/sysroot-amd64"
DL="/tmp/sdk-downloads"
LOG="/tmp/setup_toolchain.log"
AAPT2_WRAPPER="$SDK/bin/aapt2"
ZIPALIGN_WRAPPER="$SDK/bin/zipalign"

mkdir -p "$SDK" "$DL"
: >"$LOG"

step() { printf '\n\033[1;36m===== %s =====\033[0m\n' "$*"; }
ok()   { printf '  \033[1;32m[OK]\033[0m %s\n' "$*"; }
note() { printf '  \033[1;33m[..]\033[0m %s\n' "$*"; }
die()  { printf '\n\033[1;31m[FAIL] %s\033[0m\n' "$*" >&2; exit 1; }
have() { command -v "$1" >/dev/null 2>&1; }

exec > >(tee -a "$LOG") 2>&1

step "0/6 基础信息"
echo "  arch=$(uname -m)  user=$(id -un)  root=$SDK"
df -h /root | tail -1 || true
free -m | head -2 || true

# ---------------------------------------------------------------- 1. apt 依赖
step "1/6 安装依赖 (openjdk-17 / unzip / zip / qemu-user-static / binutils)"
export DEBIAN_FRONTEND=noninteractive
APT_OPTS=()
NATIVE_ARCH="$(dpkg --print-architecture 2>/dev/null || uname -m)"
# 本机可能已 `dpkg --add-architecture amd64`（sysroot 段需要），而 ports 源没有 amd64 索引，
# 限制本次 update 只取本机原生架构，避免 404 让 update 返回非 0。
if ! apt-get -o "APT::Architectures=$NATIVE_ARCH" update -y >/dev/null 2>&1; then
  note "默认 apt 源 update 失败，临时切换到清华镜像对应架构源（不改 /etc/apt）"
  . /etc/os-release
  CODENAME="${VERSION_CODENAME:-noble}"
  TUNA_BASE="http://mirrors.tuna.tsinghua.edu.cn/ubuntu/"
  case "$(uname -m)" in
    aarch64|arm64|armv7l|armv8l) TUNA_BASE="http://mirrors.tuna.tsinghua.edu.cn/ubuntu-ports/" ;;
  esac
  cat >/tmp/apt-tuna.list <<EOF
deb $TUNA_BASE $CODENAME main restricted universe multiverse
deb $TUNA_BASE $CODENAME-updates main restricted universe multiverse
deb $TUNA_BASE $CODENAME-security main restricted universe multiverse
EOF
  APT_OPTS=(-o Dir::Etc::sourcelist=/tmp/apt-tuna.list -o Dir::Etc::sourceparts=- -o APT::Get::List-Cleanup=0 -o "APT::Architectures=$NATIVE_ARCH")
  apt-get "${APT_OPTS[@]}" update -y || die "apt-get update 失败（默认源和清华源都不通）"
fi

need_install=()
have java        || need_install+=(openjdk-17-jdk-headless)
have keytool     || need_install+=(openjdk-17-jdk-headless)
have unzip       || need_install+=(unzip)
have zip         || need_install+=(zip)
have qemu-x86_64-static || need_install+=(qemu-user-static)
have file        || need_install+=(file)
have readelf     || need_install+=(binutils)
have python3     || need_install+=(python3)
have curl        || need_install+=(curl)
if [ "${#need_install[@]}" -gt 0 ]; then
  note "安装: ${need_install[*]}"
  apt-get "${APT_OPTS[@]}" install -y --no-install-recommends "${need_install[@]}" \
    || die "apt-get install 失败"
fi
ok "java: $(java -version 2>&1 | head -1)"
ok "qemu: $(qemu-x86_64-static --version 2>/dev/null | head -1 || echo missing)"

# ---------------------------------------------------------------- 2. 下载 SDK
step "2/6 下载 Android SDK 组件"
download() { # url dest
  local url="$1" dest="$2"
  if [ -s "$dest" ]; then ok "已存在 $(basename "$dest") ($(du -h "$dest" | cut -f1))"; return 0; fi
  note "下载 $url"
  python3 - "$url" "$dest" <<'PY'
import sys, urllib.request, os
url, dest = sys.argv[1], sys.argv[2]
tmp = dest + ".part"
with urllib.request.urlopen(url, timeout=60) as r, open(tmp, "wb") as f:
    total = int(r.headers.get("Content-Length") or 0)
    done = 0
    while True:
        chunk = r.read(1 << 20)
        if not chunk:
            break
        f.write(chunk)
        done += len(chunk)
        if total:
            print(f"    {done*100//total}% ({done//1048576}/{total//1048576} MB)", flush=True)
os.replace(tmp, dest)
PY
  ok "下载完成 $(basename "$dest") ($(du -h "$dest" | cut -f1))"
}

download "https://dl.google.com/android/repository/build-tools_r34-linux.zip" "$DL/build-tools_r34-linux.zip"
download "https://dl.google.com/android/repository/platform-34-ext7_r03.zip" "$DL/platform-34-ext7_r03.zip"

# ---------------------------------------------------------------- 3. 解压
step "3/6 解压到 $SDK"
if [ -x "$BT/aapt2" ] || [ -f "$BT/aapt2" ]; then
  ok "build-tools 已存在: $BT"
else
  rm -rf /tmp/sdk-bt && mkdir -p /tmp/sdk-bt
  unzip -q "$DL/build-tools_r34-linux.zip" -d /tmp/sdk-bt
  src="$(find /tmp/sdk-bt -maxdepth 3 -type f -name aapt2 | head -1)"
  [ -n "$src" ] || die "build-tools zip 中未找到 aapt2"
  rm -rf "$BT"
  mkdir -p "$(dirname "$BT")"
  mv "$(dirname "$src")" "$BT"
  ok "build-tools -> $BT"
fi
chmod +x "$BT"/aapt2 "$BT"/zipalign 2>/dev/null || true

if [ -f "$PLATFORM/android.jar" ]; then
  ok "android.jar 已存在: $PLATFORM/android.jar"
else
  rm -rf /tmp/sdk-plat && mkdir -p /tmp/sdk-plat
  unzip -q "$DL/platform-34-ext7_r03.zip" -d /tmp/sdk-plat
  jar="$(find /tmp/sdk-plat -type f -name android.jar | head -1)"
  [ -n "$jar" ] || die "platform zip 中未找到 android.jar（zip 内容可用 unzip -l 查看）"
  rm -rf "$PLATFORM"
  mkdir -p "$(dirname "$PLATFORM")"
  mv "$(dirname "$jar")" "$PLATFORM"
  ok "platform -> $PLATFORM ($(du -h "$PLATFORM/android.jar" | cut -f1))"
fi
ls -l "$BT/aapt2" "$BT/zipalign" "$PLATFORM/android.jar"

# ---------------------------------------------------------------- 4. 探 aapt2
step "4/6 直接试跑 aapt2 / zipalign (x86_64 ELF?)"
file "$BT/aapt2" "$BT/zipalign" | sed 's/^/  /'
NATIVE_OK=0
if "$BT/aapt2" version >/tmp/aapt2-native.log 2>&1; then
  NATIVE_OK=1; ok "aapt2 可直接运行: $(cat /tmp/aapt2-native.log)"
else
  note "aapt2 不能直接运行: $(head -2 /tmp/aapt2-native.log | tr '\n' ' ')"
fi

# ---------------------------------------------------------------- 5. qemu 封装
step "5/6 创建 amd64 sysroot + qemu 封装 (仅在需要时)"
if [ "$NATIVE_OK" = 0 ]; then
  note "readelf -d aapt2 依赖:"
  readelf -d "$BT/aapt2" 2>/dev/null | grep -E 'NEEDED|interpreter' | sed 's/^/    /' || true

  SYSROOT_LIBC=""
  if [ -f "$SYSROOT/usr/lib/x86_64-linux-gnu/libc.so.6" ]; then
    SYSROOT_LIBC="$SYSROOT/usr/lib/x86_64-linux-gnu/libc.so.6"
  elif [ -f "$SYSROOT/lib/x86_64-linux-gnu/libc.so.6" ]; then
    SYSROOT_LIBC="$SYSROOT/lib/x86_64-linux-gnu/libc.so.6"
  fi
  if [ -z "$SYSROOT_LIBC" ]; then
    # 本机 apt 源是 ports.ubuntu.com（只有 arm64），amd64 包必须走清华的普通 ubuntu 源。
    note "本机 apt 源是 ports（仅 arm64），amd64 包改用清华普通 ubuntu 源下载"
    . /etc/os-release
    AMD_CODENAME="${VERSION_CODENAME:-noble}"
    AMD_LIST=/tmp/amd64-src/amd64.list
    mkdir -p "$(dirname "$AMD_LIST")"
    cat >"$AMD_LIST" <<EOF
deb [arch=amd64] http://mirrors.tuna.tsinghua.edu.cn/ubuntu/ $AMD_CODENAME main universe
deb [arch=amd64] http://mirrors.tuna.tsinghua.edu.cn/ubuntu/ $AMD_CODENAME-updates main universe
deb [arch=amd64] http://mirrors.tuna.tsinghua.edu.cn/ubuntu/ $AMD_CODENAME-security main universe
EOF
    AMD_OPTS=(-o Dir::Etc::sourcelist="$AMD_LIST" -o Dir::Etc::sourceparts=- -o APT::Get::List-Cleanup=0)
    dpkg --add-architecture amd64 || true
    apt-get "${AMD_OPTS[@]}" update -y || die "清华 amd64 源 apt-get update 失败"
    mkdir -p /tmp/amd64-debs && rm -f /tmp/amd64-debs/*.deb
    # 实测 aapt2 的 NEEDED 只有 libdl/libpthread/libm/librt/libgcc_s/libc + ld-linux，
    # libc6 + libgcc-s1 两个包就够，不需要 libstdc++/libc++/zlib。
    for p in libc6 libgcc-s1; do
      ( cd /tmp/amd64-debs && apt-get "${AMD_OPTS[@]}" download "$p:amd64" ) \
        || die "下载 $p:amd64 失败（检查清华 amd64 源是否可达）"
      ok "下载 $p:amd64"
    done
    mkdir -p "$SYSROOT"
    for d in /tmp/amd64-debs/*.deb; do
      [ -e "$d" ] || continue
      dpkg-deb -x "$d" "$SYSROOT"
    done
  else
    ok "sysroot 已存在: $SYSROOT_LIBC"
  fi

  # Ubuntu 24.04 的 deb 是 usr-merge 布局（只有 /usr/lib、/usr/lib64），
  # qemu 会按 /lib64/ld-linux-x86-64.so.2 找动态链接器，必须补两个顶级符号链接。
  if [ ! -e "$SYSROOT/lib" ] && [ ! -L "$SYSROOT/lib" ] && [ -d "$SYSROOT/usr/lib" ]; then
    ln -s usr/lib "$SYSROOT/lib" && ok "补符号链接 $SYSROOT/lib -> usr/lib"
  fi
  if [ ! -e "$SYSROOT/lib64" ] && [ ! -L "$SYSROOT/lib64" ] && [ -d "$SYSROOT/usr/lib64" ]; then
    ln -s usr/lib64 "$SYSROOT/lib64" && ok "补符号链接 $SYSROOT/lib64 -> usr/lib64"
  fi

  ld_ok=0
  for candidate in "$SYSROOT/lib64/ld-linux-x86-64.so.2" \
                   "$SYSROOT/usr/lib64/ld-linux-x86-64.so.2" \
                   "$SYSROOT/usr/lib/x86_64-linux-gnu/ld-linux-x86-64.so.2"; do
    if [ -e "$candidate" ]; then ld_ok=1; ok "动态链接器: $candidate"; break; fi
  done
  [ "$ld_ok" = 1 ] || die "sysroot 里没有 ld-linux-x86-64.so.2（libc6:amd64 没解出来或 usr-merge 链接缺失）"

  mkdir -p "$SDK/bin"
  for t in aapt2 zipalign; do
    real="$BT/$t"
    [ -f "$real" ] || continue
    cat >"$SDK/bin/$t" <<EOF
#!/bin/sh
# 封装：用 qemu-user 运行 x86_64 版 $t，动态库走 $SYSROOT
exec env QEMU_LD_PREFIX="$SYSROOT" qemu-x86_64-static "$real" "\$@"
EOF
    chmod +x "$SDK/bin/$t"
    ok "封装 $SDK/bin/$t"
  done
fi

export PATH="$SDK/bin:$PATH"
if [ -x "$SDK/bin/aapt2" ]; then AAPT2_BIN="$SDK/bin/aapt2"; else AAPT2_BIN="$BT/aapt2"; fi
if [ -x "$SDK/bin/zipalign" ]; then ZIPALIGN_BIN="$SDK/bin/zipalign"; else ZIPALIGN_BIN="$BT/zipalign"; fi
if "$AAPT2_BIN" version >/tmp/aapt2-final.log 2>&1; then
  ok "aapt2 可用: $(cat /tmp/aapt2-final.log)"
else
  echo "--- aapt2 输出 ---"; cat /tmp/aapt2-final.log || true
  echo "--- sysroot 动态库 ---"; find "$SYSROOT" -name '*.so*' 2>/dev/null | head -40 || true
  die "aapt2 仍无法运行，请把上面输出发给 toolchain"
fi
if "$ZIPALIGN_BIN" 2>&1 | grep -q "Zip alignment"; then
  ok "zipalign 可运行: $("$ZIPALIGN_BIN" 2>&1 | head -1)"
else
  note "zipalign 可能不可用，build.sh 会退化为 python 对齐（tools/align_apk.py）"
fi

# ---------------------------------------------------------------- 6. 汇总
step "6/6 工具汇总"
java -version 2>&1 | sed 's/^/  /'
JAVAC_V="$(javac -version 2>&1)"; echo "  $JAVAC_V"
echo "  keytool: $(keytool 2>&1 | head -1)"
D8V="$(java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --version 2>&1 | tail -1)"
echo "  d8: $D8V"
APKSIGNER_V="$(java -jar "$BT/lib/apksigner.jar" version 2>&1 | tail -1)"
echo "  apksigner: $APKSIGNER_V"
echo "  aapt2: $("$AAPT2_BIN" version 2>&1 | tail -1)"
echo "  zipalign: $ZIPALIGN_BIN"
printf '%s\n' \
  "SDK=$SDK" "BT=$BT" "PLATFORM=$PLATFORM" "SYSROOT=$SYSROOT" \
  "java=$(java -version 2>&1 | head -1)" "d8=$D8V" "apksigner=$APKSIGNER_V" \
  >"$SDK/TOOLCHAIN.ok"
ok "工具链就绪，标记写入 $SDK/TOOLCHAIN.ok"
echo
echo "下一步：bash tools/probe_build.sh   # 用最小工程验证整条管线"
