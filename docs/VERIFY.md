# 构建与验证记录（v5.5 · 2026-12-14）

环境：Android 16 手机内的 Ubuntu 24.04 proot（aarch64）/ OpenJDK 17 /
build-tools 34.0.0 + platform android-34（aapt2、zipalign 经 qemu-user 运行）/ d8 8.2.2

## 1. 密码核心单元测试
```
$ bash tools/tests/run-tests.sh
断言总数: 195，失败: 0
结果: 全部通过
```

## 2. 正式构建（v5.5）
```
$ bash build.sh
[BUILD SUCCESS]
输出: output/PassGen.apk (188 KB)
```
- versionCode 29 / versionName 5.5
- apksigner v1/v2/v3 通过；zipalign 通过；无任何权限

## 3. v5.5 改动
- 「设置 → 关于密码生成器」：
  - 顶部显示当前版本号
  - 设置列表里「关于密码生成器」右侧显示 v5.5
  - 新增可滚动的「更新记录」，列出 1.2 到 5.5 每个版本的一句话说明（最新在前）
- 版本号与更新记录集中在 MainActivity 的 APP_VERSION / CHANGELOG 常量，后续升级只需改这两处。

## 4. 产物
- `output/PassGen.apk`（188 KB）
- 手机：`/sdcard/Download/DSH-Go/密码生成器-5.5.apk`
- 自签名 RSA-2048（dsh，10000 天），包名 io.dsh.passgen
- SHA-256：`83b88bc47df7854d4da5e9eccaa60d1671d03328bd5f9bff884bade58f62f05e`

## 5. 未覆盖项
- 未在真机自动安装（Shizuku/ADB 未开启），关于页排版需用户确认。
