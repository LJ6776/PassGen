# PassGen 无 Gradle APK 构建工具链

本项目不使用 Gradle / Android Gradle Plugin。构建管线由 `build.sh` 串起 aapt2 → javac → d8 →
zipalign → apksigner，运行在 Android 手机上的 Ubuntu 24.04 (proot, aarch64) 环境里。

```
app/src/main/{AndroidManifest.xml,res/}  ──aapt2 compile+link──▶ build/base.apk + build/gen/R.java
app/src/main/java/**/*.java             ──javac --release 11───▶ build/classes/**/*.class
build/classes/**                        ──d8──▶ build/dex/classes.dex ──▶ 写入 APK ──▶ zipalign ──▶ apksigner ──▶ output/PassGen.apk
```

## 1. 组件清单

| 组件 | 位置 | 说明 |
| --- | --- | --- |
| OpenJDK 17 | `/usr/lib/jvm` | javac（`--release 11`）、keytool、d8、apksigner 的运行环境 |
| build-tools 34.0.0 | `/opt/android-sdk/build-tools/34.0.0` | 含 aapt2、zipalign（**x86_64 ELF**）、lib/d8.jar、lib/apksigner.jar |
| platform android-34 | `/opt/android-sdk/platforms/android-34/android.jar` | compileSdk 34 的 `android.jar` |
| qemu-user-static | `/usr/bin/qemu-x86_64-static` | 在 aarch64 上执行 x86_64 的 aapt2 / zipalign |
| amd64 sysroot | `/opt/sysroot-amd64` | 从 Ubuntu amd64 deb 里解出的 `libc6` + `libgcc-s1`（含 usr-merge 符号链接），供 qemu 用 |
| 工具封装 | `/opt/android-sdk/bin/{aapt2,zipalign}` | 带 `QEMU_LD_PREFIX` 的 sh 封装，`build.sh` 优先用它 |
| python3 | 系统自带 | 下载 SDK、把 `classes.dex` 以 STORE 写进 APK、zipalign 兜底 |

安装/检查：`bash tools/setup_toolchain.sh`，成功后写 `/opt/android-sdk/TOOLCHAIN.ok`
（内含 java/d8/apksigner 实测版本），日志在 `/tmp/setup_toolchain.log`。

### 实测版本（2026-12-13，aarch64 proot）

- aapt2（经 qemu）：`Android Asset Packaging Tool (aapt) 2.19-10229193`，单次 `aapt2 version` 约 0.1s
- JDK：APT 安装的 OpenJDK 17（`java -version` / `javac -version` 实际输出见 `TOOLCHAIN.ok`）
- d8 / apksigner：build-tools 34.0.0 自带 jar，版本在 setup 末尾打印并写入 `TOOLCHAIN.ok`
- `platforms/android-34/android.jar` 来自 `platform-34-ext7_r03.zip`（解压后目录名可能是 `android-34`，脚本按 `android.jar` 自动定位）

## 2. qemu 封装原理

官方 build-tools 的 `aapt2`/`zipalign` 只提供 linux-x86_64 二进制，而手机是 aarch64，直接执行会
`Exec format error`。方案是 qemu user-mode 翻译：

1. 本机 apt 源是 `ports.ubuntu.com`（**只有 arm64**），所以 `dpkg --add-architecture amd64` 后
   默认源里找不到任何 `:amd64` 包。必须临时加**清华普通 ubuntu 源**（带 `[arch=amd64]`），
   只对这一条 `apt-get` 生效，不改 `/etc/apt`：

   ```sh
   # /tmp/amd64-src/amd64.list
   deb [arch=amd64] http://mirrors.tuna.tsinghua.edu.cn/ubuntu/ noble main universe
   deb [arch=amd64] http://mirrors.tuna.tsinghua.edu.cn/ubuntu/ noble-updates main universe
   deb [arch=amd64] http://mirrors.tuna.tsinghua.edu.cn/ubuntu/ noble-security main universe
   # apt-get -o Dir::Etc::sourcelist=/tmp/amd64-src/amd64.list -o Dir::Etc::sourceparts=- \
   #         -o APT::Get::List-Cleanup=0 update
   ```

2. 实测 aapt2 的 `NEEDED` 只有 libdl/libpthread/libm/librt/libgcc_s/libc + 动态链接器，
   因此**只需 `libc6:amd64` + `libgcc-s1:amd64` 两个 deb**，`dpkg-deb -x` 解到
   `/opt/sysroot-amd64`（不需要 libstdc++/libc++/zlib；换别的 build-tools 版本时先用
   `readelf -d` 复核）。
3. Ubuntu 24.04 的 deb 是 **usr-merge 布局**，解出来只有 `/usr/lib`、`/usr/lib64`，而 qemu 按
   `/lib64/ld-linux-x86-64.so.2` 找动态链接器，必须补两个顶级符号链接，否则报
   `Could not open '/lib64/ld-linux-x86-64.so.2': No such file or directory`：

   ```sh
   ln -s usr/lib   /opt/sysroot-amd64/lib
   ln -s usr/lib64 /opt/sysroot-amd64/lib64
   ```

4. `QEMU_LD_PREFIX=/opt/sysroot-amd64` 让 qemu 在 sysroot 里找动态链接器和 `.so`，
   不需要 binfmt_misc（proot 里也没有），也不需要改 `/etc/ld.so.cache`。
5. 封装脚本（`setup_toolchain.sh` 自动生成，幂等）：

```sh
#!/bin/sh
exec env QEMU_LD_PREFIX=/opt/sysroot-amd64 qemu-x86_64-static \
    /opt/android-sdk/build-tools/34.0.0/aapt2 "$@"
```

`d8` 与 `apksigner` 是纯 Java，**不需要** qemu：

```sh
java -cp  /opt/android-sdk/build-tools/34.0.0/lib/d8.jar com.android.tools.r8.D8 --min-api 21 ...
java -jar /opt/android-sdk/build-tools/34.0.0/lib/apksigner.jar verify --print-certs output/PassGen.apk
```

验证：`/opt/android-sdk/bin/aapt2 version` 能打印版本即 OK。qemu 有翻译开销，aapt2 资源编译
会比原生慢 5–20 倍，本项目资源很少，单次构建通常几秒内完成。

## 3. build.sh 各阶段

| 阶段 | 命令要点 | 产物 |
| --- | --- | --- |
| 0 环境检查 | 检查 SDK/JDK/Manifest/res/java 是否存在 | – |
| 1 清理 | `rm -rf build/`、删旧 APK | `build/{res,gen,classes,dex}` |
| 2 keystore | 缺失时 `keytool -genkeypair`（alias `dsh`，密码 `dsh-passgen`，RSA 2048，10000 天） | `keystore/dsh-release.jks` |
| 3 compile | `aapt2 compile --dir app/src/main/res -o build/res.zip` | `build/res.zip` |
| 4 link | `aapt2 link -o build/base.apk -I android.jar --manifest AndroidManifest.xml build/res.zip --java build/gen --min-sdk-version 21 --target-sdk-version 34 --version-code 1 --version-name 1.2`。**编译后的 `res.zip` 必须作为位置参数**；`-R` 是 overlay 专用，普通资源用 `-R` 会报 `resource ... does not override an existing resource`（要 overlay 才配 `-R`+`--auto-add-overlay`） | `build/base.apk`、`build/gen/io/dsh/passgen/R.java` |
| 5 javac | `javac --release 11 -encoding UTF-8 -classpath android.jar -d build/classes @sources.txt`（源码列表包含 `build/gen` 的 R.java） | `build/classes/**` |
| 6 d8 | `java -cp lib/d8.jar com.android.tools.r8.D8 --min-api 21 --output build/dex <所有 .class>` | `build/dex/classes.dex` |
| 6+ 打包 dex | python3 `zipfile` 把 `classes.dex` 以 **STORE（无压缩）** 写入 APK 根目录（不依赖 `zip` 命令行为） | `build/with-dex.apk` |
| 7 对齐 | `zipalign -f -p 4`；失败则 `python3 tools/align_apk.py` 兜底 | `build/aligned.apk` |
| 8 签名 | `apksigner sign --ks keystore/dsh-release.jks --ks-key-alias dsh --ks-pass pass:dsh-passgen --key-pass pass:dsh-passgen --out output/PassGen.apk` | `output/PassGen.apk` |
| 8 校验 | `apksigner verify --verbose --print-certs` + `aapt2 dump badging`（包名必须是 `io.dsh.passgen`，否则非 0 退出） | 失败即整体失败 |

脚本 `set -euo pipefail`，任何阶段失败都会打印失败行号并以非 0 退出。重复执行安全（先清理 `build/`）。

### 用法

```sh
cd /root/workspace/PassGen
bash build.sh                 # 构建真实工程 -> output/PassGen.apk
PROJECT_ROOT=/tmp/probe bash build.sh   # 用同一个脚本构建任意同构工程（探针复用）
```

## 4. 探针（最小工程）

`tools/probe_build.sh` 会在 `/tmp/probe` 生成一个 hello-world 工程（Manifest + `res/values/strings.xml` +
`MainActivity.java`），然后调用**真正的 `build.sh`** 走完整条管线，用来在源码未就绪时验证工具链：

```sh
bash tools/probe_build.sh
# 全绿时输出 ===== PROBE OK =====，APK 在 /tmp/probe/output/PassGen.apk
```

它不会读写 `app/src`，可重复执行。

## 5. 常见错误与修法

| 现象 | 原因 | 修法 |
| --- | --- | --- |
| `aapt2: Exec format error` / `cannot execute binary file` | aapt2 是 x86_64 ELF | 重新跑 `setup_toolchain.sh` 生成 `$SDK/bin/aapt2` qemu 封装；`build.sh` 会优先用它 |
| `error: resource string/app_name does not override an existing resource`（aapt2 link） | 把编译产物 `res.zip` 当 overlay 传给了 `-R` | `-R` 只用于 overlay；普通资源把 `res.zip` 作为**位置参数**：`aapt2 link ... "$BUILD/res.zip" --java ...` |
| `apt-get download libc6:amd64` 全部报"源里没有该包名" | 本机 apt 源是 `ports.ubuntu.com`（只有 arm64） | 用临时清华普通 ubuntu 源（`deb [arch=amd64]`），见 §2 第 1 条；只需 `libc6:amd64` + `libgcc-s1:amd64` |
| `Could not open '/lib64/ld-linux-x86-64.so.2': No such file or directory` 或 `error while loading shared libraries` | sysroot 是 usr-merge 布局（只有 `/usr/lib`、`/usr/lib64`），缺顶级 `lib`/`lib64` 链接 | `ln -s usr/lib /opt/sysroot-amd64/lib`、`ln -s usr/lib64 /opt/sysroot-amd64/lib64`；`setup_toolchain.sh` 已自动补。仍缺 `.so` 时用 `readelf -d` 看 NEEDED 再补 deb |
| qemu 报 `mmap` / 段错误 | proot 与 qemu 的地址空间冲突 | 试 `qemu-x86_64-static -R`（保留 guest VA）或换 aarch64 版 aapt2（Termux aapt）；再不行用纯 python 生成 binary AXML（最后手段，资源复杂度受限） |
| `package android.view does not exist` | 漏 `-I android.jar` 或 classpath 写错 | 检查 `-classpath "$ANDROID_JAR"` |
| `invalid source release: 11` / `--release` 不被识别 | JDK 版本过低 | 装 openjdk-17，`javac -version` 应为 17 |
| `d8: ... Unsupported class file major version` | class 文件过高或 JDK 太新导致 d8 不识别 | d8 用 JDK 17 跑，`javac --release 11` 产出 class 版本 55 以内 |
| `zipalign` 不可用 | qemu 封装失败 | `build.sh` 自动退化为 `tools/align_apk.py`（纯 python 对齐 STORE 条目） |
| `Failed to load signer` / `keystore was tampered` | keystore 密码或 alias 不一致 | 固定 alias=`dsh`、pass=`dsh-passgen`；损坏就删掉 `keystore/dsh-release.jks` 重新生成 |
| `java.security.KeyStoreException: ... PKCS12` 告警 | keytool 默认 PKCS12，storepass=keypass 时仅告警 | 可忽略；签名照常 |
| `apksigner verify` 失败 | 对齐/签名步骤顺序错（必须 先 zipalign 再 sign） | 保持 `build.sh` 顺序，不要签名后再 zipalign |
| APK 装不上 `INSTALL_PARSE_FAILED_NO_CERTIFICATES` | 未签名或签名损坏 | 跑 `apksigner verify --print-certs output/PassGen.apk` 确认 |
| 启动闪退 `ClassNotFoundException: io.dsh.passgen.MainActivity` | `classes.dex` 没进 APK 或 manifest 类名不对 | `unzip -l output/PassGen.apk` 应看到根目录 `classes.dex`；确认 Manifest `android:name=".MainActivity"` |

## 6. 改版本号 / 包名 / minSdk

- **versionCode / versionName**：只改 `build.sh` 顶部的 `VERSION_CODE=1`、`VERSION_NAME="1.2"`（通过
  `aapt2 link --version-code/--version-name` 注入，Manifest 里不用写）。
- **minSdk / targetSdk**：改 `build.sh` 的 `MIN_SDK=21`、`TARGET_SDK=34`（同时保证
  `platforms/android-34/android.jar` 的 compileSdk 足够，targetSdk 不能高于 compileSdk）。
- **包名**：改 `app/src/main/AndroidManifest.xml` 的 `package="..."`，同时把
  `app/src/main/java/io/dsh/passgen/` 目录与所有 `package io.dsh.passgen;` 一起改；
  `R.java` 由 aapt2 按 Manifest 包名自动生成，无需手改。
- **应用名/图标**：`res/values/strings.xml` 的 `app_name`、`res/mipmap-*/ic_launcher.png`。
- **签名**：正式发布请换成自己的 keystore，并在 `build.sh` 顶部改 `KS`/`JKS_ALIAS`/`JKS_PASS`。

## 7. 产物

- `output/PassGen.apk`：已签名的 release APK（v1+v2，minSdk 21 会自动启用 v1）。
- `build/`：中间产物（不提交）。
- `keystore/dsh-release.jks`：测试用签名密钥（密码 `dsh-passgen`，alias `dsh`），**仅限本项目内部测试**。

## 8. 已知限制

- 无 Gradle ⇒ 不支持 `implementation` 依赖、AAR、Kotlin、DataBinding、资源合并（多 module）、BuildConfig、
  ProGuard/R8 minify、AAPT2 daemon 等；本项目是纯 Android Framework + 纯 Java，够用。
- 没有 `androidx`：Activity/Widgets/Theme 全部用 Framework 类，minSdk 21 起可用。
- 构建产物未做 `zopfli`/`png 压缩`、未去 debug 信息，体积略大；需要时另行优化。
