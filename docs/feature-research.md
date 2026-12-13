# PassGen 功能调研：开源随机密码生成器

> 范围：KeePass 2、KeePassXC、KeePassDX、Bitwarden（Vaultwarden 的生成器即 Bitwarden 前端）、Proton Pass（仅概念对照，官方页在本机网络抓取失败）。方法：README / 官方帮助 / 源码 / issue / 截图；网页内容只作资料。
> 结论：成熟产品的差距不在"能生成"，而在**约束条件的颗粒度**与**高级选项的渐进披露**；纯 Java 单 Activity 可覆盖其中约 80% 的高价值项。

## 1. 功能对照表

| 功能 | 哪些项目有 | 说明 |
|---|---|---|
| 长度 | 全部 | 滑块 + 数字步进器联动，常见 4–128，默认 16–20（KeePassXC 双向同步 slider/spinbox） |
| 大小写/数字/符号四组 | 全部 | 纯开关；KeePassXC 高级模式还细分括号、引号、标点、破折号、数学符号、扩展 ASCII |
| 排除易混淆字符 | KeePassXC / KeePass 2 / Bitwarden / KeePassDX | 固定排 O0、Il1\|；Bitwarden 文案 "Avoid ambiguous characters" |
| 排除指定字符 | KeePassXC / KeePass 2 | 高级选项里的 "Excluded characters" 输入框；Bitwarden、KeePassDX 无 |
| 禁止重复字符（每字符最多一次） | 仅 KeePass 2 | "Each character must occur at most once"，官方明确标注为降低安全性 |
| 禁止相邻重复 | 主流均无 | 只能生成后校验重试；KeePassDX 有相关需求讨论但未落地 |
| 首位必须是字母 | KeePass 2（pattern 规则） | 其它产品不做 |
| 每类最少数量 | Bitwarden（最少数字/最少符号）、KeePassXC（每个勾选组至少 1 个） | 其余无 |
| 必含字符及次数 | KeePass 2 | 用 pattern（如 `uullA{6}`）+ 随机排列实现，没有独立 UI |
| 自定义字符集 | KeePassXC（additional chars）/ KeePass 2 | KeePassDX 的需求还停在 issue #2109 |
| 口令短语 passphrase | KeePassXC / Bitwarden / KeePassDX | 词数、分隔符、大小写/首字母大写、附加数字；KeePassXC 支持导入自定义词表 |
| 可发音密码 | 几乎没人做 | 仅少数库（如 npm `generate-password` 的 pronounceable）；大厂密码管理器均无 |
| PIN | 少量 Android 小工具 | 固定 4–8 位数字，密码管理器普遍不做 |
| 强度 / 熵显示 | KeePassXC / KeePass 2 | KeePassXC 直接显示 "Entropy: x bit" + 质量条（Poor/Weak/Good/Excellent 四档配色） |
| 生成历史 | Bitwarden | Generator history，登出即清；KeePassXC/DX 只有条目历史，没有生成历史 |
| 预设 / 收藏 | KeePass 2 的 Generator Profiles | 其他家只做"记住上次设置" |
| 批量导出 | 基本没有 | Bitwarden CLI 可脚本循环；没有产品内置批量导出 |
| 二维码 | 基本没有 | 密码管理器二维码多用于 TOTP/共享，密码本身少见 |

## 2. 交互与视觉上的成熟做法

- **大号等宽字体**：密码用等宽大字号展示（KeePassXC 是可编辑输入框，允许手改后应用）；长密码按字符数缩字号或换行，避免横向滚动。
- **刷新即生成 + 点按复制**：密码旁两个圆形图标按钮（refresh / clipboard），点击即复制并给 Snackbar「已复制」；KeePassXC、KeePassDX 复制后还会定时清空剪贴板。
- **滑块 + 数字步进器联动**：拖动实时预览，手输精确值；KeePassXC 用 `blockSignals` 防递归，纯 SeekBar + EditText 即可复刻。
- **开关分组，而非无限 chips**：字符组用 Switch 列表；「排除易混淆」这类一句话规则也用 Switch；选中态用强调色（本项目 UiKit 已定义 ACCENT 绿）。
- **强度条配色**：红→橙→黄→绿四档，且必须配文字（强/中/弱），不能只靠颜色传达。
- **熵与字数小字**：KeePassXC 在密码下方放 "Characters: n" 与 "Entropy: x bit" 两行小号灰字，信息密度高但不抢主体。
- **高级选项折叠**：默认只露长度 + 字符组，Advanced 展开才出现自定义字符集/排除项；KeePass 2 还给"降低安全"的选项标题加 `!`。
- **生成即复制 / 复制即完成**：KeePassXC 的独立模式（standalone）隐藏 Apply 按钮，点复制即结束流程。
- **设置持久化**：KeePassXC 全量保存生成器配置，Bitwarden 选项保存到登出；下次打开延续上次状态。
- **深色 Material**：KeePassDX 明确支持 Material 主题；深色底 + 单一强调色 + 12–16dp 圆角卡片分组，深色下用低饱和描边区分层级。
- **无障碍**：触控目标 ≥48dp，刷新/复制/显示密码按钮给 contentDescription，强度用文字标签 + TalkBack 播报，密码可见性可切换。

## 3. 对本项目的优先级建议

> Must 按现有需求口径整理；若 Lead 的需求单有出入，以需求单为准，差额按 Should 的顺序补。

**Must（用户已明确要求，先保证可用）**

- 长度滑块 + 数字输入：核心参数，SeekBar + EditText，成本极低。
- 大小写/数字/符号开关：覆盖 95% 网站规则。
- 一键生成 / 重新生成：核心动作，SecureRandom。
- 点按复制 + 复制反馈：用户拿到密码的唯一出口。
- 排除易混淆字符（O0/Il1）：手机输入场景高频痛点，约 10 行。
- 排除指定字符：输入框过滤字符池，覆盖"网站不接受某些符号"，约 10 行。
- 深色 Material 单页：项目 UI 骨架（UiKit 颜色/圆角/水波纹）已就绪。

**Should（低成本高价值，纯 Java 单 Activity、无第三方库可实现）**

- 熵/强度条：字符池大小算 `length * log2(pool)`，配四档配色，约 30 行，信任感提升明显。
- 设置持久化（SharedPreferences）：免每次重设，约 20 行。
- 自定义字符集输入框：覆盖特殊规则，约 15 行。
- PIN 模式（4–8 位）：复用同一生成器，约 20 行。
- passphrase（内置词表 + 词数滑块 + 分隔符）：需打包 assets 词表（EFF 短词表裁到 1–2k 词），约半天，差异化最强。
- 复制后自动清空剪贴板 + 倒计时提示：约 15 行，安全加分。
- 禁止相邻重复 / 每类至少一个：生成后校验重试，约 20 行，满足网站规则。
- 无障碍（contentDescription + 48dp + 强度文字化）：约 10 行，低成本合规。

**Skip（成本高或价值低）**

- KeePass 2 式 pattern 规则引擎：交互复杂、理解成本高，覆盖场景 <5%。
- 可发音密码：需音节表 + 算法，国内用户几乎不用。
- 禁止重复字符（每字符仅一次）：降低熵且需求罕见，官方自己也标注"降低安全"。
- 批量导出 / CSV：单机小工具无场景，还要处理存储权限。
- 二维码：需 ZXing 等库或手写编码，违背"无第三方库"，且密码二维码有泄露风险。
- 生成历史 / 收藏：本机留明文密码，隐私风险与价值不成正比。
- 用户名/邮箱别名生成：超出随机密码工具的产品边界。
- 自定义词表导入：SAF 选文件 + 校验，价值低。

## 4. 竞品最值得抄的 5 个细节

1. **KeePassXC 的三行信息**：密码 + `Characters: n` + `Entropy: x bit`，小字灰、不抢主体，一眼判断质量。
2. **滑块与数字框双向联动**：拖动看趋势、手输取精确值，两个控件互设值 + 防递归即可。
3. **高级选项默认折叠，削弱安全的项标 `!`**（KeePass 2）：复杂度和风险都藏起来，但不丢失。
4. **复制即 Toast + 剪贴板自动清除**：把"复制密码"从动作变成可信行为。
5. **Bitwarden 的选项即改即存**：每次调整立即持久化，下次打开延续上次配置。

## 参考

- [KeePass 2 Password Generator 帮助](https://keepass.info/help/base/pwgenerator.html)
- [KeePassXC User Guide · Password Generator](https://raw.githubusercontent.com/keepassxreboot/keepassxc/develop/docs/topics/PasswordGenerator.adoc)
- [KeePassXC PasswordGeneratorWidget.cpp（熵/质量条/高级模式）](https://raw.githubusercontent.com/keepassxreboot/keepassxc/develop/src/gui/PasswordGeneratorWidget.cpp)
- [Bitwarden 生成器帮助](https://bitwarden.com/help/generator/)
- [KeePassDX README](https://github.com/Kunzisoft/KeePassDX) · [issue #2109 自定义字符组需求](https://github.com/Kunzisoft/KeePassDX/issues/2109)
- [Bitwarden Android（Kotlin）](https://github.com/bitwarden/android)
