# 密码生成器 · PassGen（Android APK）

纯本地、离线的随机密码生成器。纯 Android Framework（无 AndroidX、无第三方库），
Android 5.0（API 21）及以上可安装。

- 安装包：仓库根目录 `PassGen-5.5.apk`，或本地构建输出 `output/PassGen.apk`（签名版，versionName 5.5 / versionCode 29）
- 构建：不使用 Gradle，`aapt2 → javac → d8 → zipalign → apksigner`
- 随机源：`java.security.SecureRandom`（CSPRNG），无取模偏差；同批密码自动去重
- 隐私：无网络权限，密码只在内存与剪贴板中

## 功能

| 类别 | 功能 |
| --- | --- |
| 模式 | 顶部「模式」：极简（结果+长度+组数+类型开关）/ 高级（字符组成+显示方式+更多选项折叠）/ 专业（更多选项默认展开） |
| 设置 | 外观：跟随手机 / 亮色 / 暗色；关于 |
| 长度 | 2–100 位；滑杆拖动或数字直接输入 |
| 组数 | 1–50 组；同批密码自动去重，组合不足时只生成不重复部分并提示 |
| 字符类型 | 大写/小写/数字/符号；每类可启用，2 类以上时显示数量 |
| 数量联动 | 1 类时隐藏数量、全部该类；2 类以上每类 ≥1、数量合计 = 密码长度；未手动改时拖长度随机分配，手动改过后按比例缩放 |
| 必含字符 | 逐个添加字符，每个字符单独设置至少出现次数 |
| 位置与重复 | 末位规则（不限/字母/数字/符号）、首尾不能相同、同一字符最多出现次数 |
| 自定义字符集 | 大写/小写/数字各自只允许指定字符；自定义符号集、额外/排除字符 |
| 吉祥数字 | 520、1314、888、666、168 等吉祥/谐音数字随机拼接 1–3 段（强度低，会提示） |
| 密码短语 | 内置 912 个英文单词；单词数 2–10、分隔符、首字母大写、末尾加数字 |
| 预设方案 | 强密码 / 易读 / 纯数字 / 长密码 / 短语 / 谐音 |
| 生成历史 | 本次运行最近 40 条，点按复制、一键清空（不落盘） |
| 结果展示 | 排版自适应；字号可自定义 12–36sp；方向 上下/左右；左右翻页每页偶数；点密码即复制 |
| 其他 | 熵与五档强度、排除易混淆、禁止相邻重复、整串不重复、首位字母、错误提示 |

## GitHub

https://github.com/LJ6776/PassGen

仓库根目录提供 `PassGen-5.5.apk` 直接下载安装；源码、构建脚本、文档、keystore 均在仓库中。

## 目录结构

```
PassGen/
├── app/src/main/java/io/dsh/passgen/
│   ├── MainActivity.java   # 界面与交互
│   ├── UiKit.java          # 双主题调色板与控件工具
│   ├── Config.java         # 生成配置（纯 Java）
│   ├── PasswordCore.java   # 生成算法（纯 Java）
│   └── WordList.java       # 短语词表（912 词）
├── app/src/main/res/       # manifest、图标、主题资源
├── build.sh                # 一键构建 + 签名 + 校验
├── tools/                  # 工具链安装、探针、图标、测试（195 条断言）
├── keystore/               # 自签名密钥
├── docs/                   # 工具链说明、功能调研、验收记录
└── output/PassGen.apk
```

## 构建

```bash
cd PassGen
bash tools/setup_toolchain.sh    # 首次：JDK + Android SDK + qemu（约 300MB）
bash tools/tests/run-tests.sh    # 密码核心单元测试（195 条断言）
bash build.sh                    # 产出 output/PassGen.apk（约 6 秒）
```

本机是 aarch64 Ubuntu（proot），官方 build-tools 的 aapt2/zipalign 是 x86_64，
脚本会用 qemu-user + amd64 sysroot 生成封装，原理见 `docs/toolchain.md`。

## 安装

手机下载目录 `DSH-Go/密码生成器-5.5.apk`，或用文件管理器打开 `output/PassGen.apk`
安装（需允许“安装未知来源应用”）。包名 `io.dsh.passgen`，自签名（RSA-2048，
10000 天），不联网。旧版可直接覆盖安装，设置自动迁移。

## 已知限制

- 自签名 APK，不上架应用商店；升级必须用同一密钥（keystore 在仓库）。
- 生成历史只保存在本次运行内存中。
- 组数多时结果是长页面，可整页滚动。
