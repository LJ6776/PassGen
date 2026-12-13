package io.dsh.passgen;

/**
 * 密码生成配置。纯 Java 数据对象，不依赖 Android。
 *
 * <p>注意：字段是 public，UI 层可直接赋值；生成核心只读取配置，不会修改它。</p>
 */
public final class Config implements Cloneable {

    public int length = 16;
    public int count = 1;

    public boolean useUpper = true;
    public boolean useLower = true;
    public boolean useDigits = true;
    public boolean useSymbols = true;

    /** 非空时替换默认符号集（按字符去重）。 */
    public String customSymbols = "";
    /** 额外字符，始终加入可用池（除非被排除）。 */
    public String extraChars = "";
    /** 额外排除字符。 */
    public String excludeChars = "";
    /** 是否排除易混淆字符。 */
    public boolean excludeAmbiguous = false;

    /** 禁止相邻字符相同。 */
    public boolean noAdjacentRepeat = true;
    /** 整个密码内字符不重复。 */
    public boolean noAnyRepeat = false;
    /** 第一位必须是字母（A-Z / a-z）。 */
    public boolean firstMustBeLetter = false;

    public int minUpper = 0;
    public int minLower = 0;
    public int minDigits = 0;
    public int minSymbols = 0;

    /** 每类字符至少固定的数量；-1 表示未设置（等同不固定），>=0 表示至少这么多个。 */
    public int fixedUpper = -1;
    public int fixedLower = -1;
    public int fixedDigits = -1;
    public int fixedSymbols = -1;

    /** 必须出现的字符（去重）。 */
    public String requiredChars = "";
    /** 每个必须字符至少出现几次（小于 1 按 1 处理）。 */
    public int requiredEach = 1;
    /** 每字符必含数量，格式 "A=2;b=1;!=1"；空串表示无。字符为单个 UTF-16 char，次数 >= 1。 */
    public String requiredEntries = "";

    // ------------------------------------------------------------------
    // 位置规则
    // ------------------------------------------------------------------

    /** 末位字符类型：-1 不限；0 字母；1 数字；2 符号。 */
    public int lastCharType = -1;
    /** 首尾字符不能相同。 */
    public boolean firstLastDifferent = false;

    // ------------------------------------------------------------------
    // 重复上限
    // ------------------------------------------------------------------

    /** 同一字符最多出现次数：0 表示不限；>0 时整个密码内每个字符最多出现这么多次。 */
    public int maxCharRepeat = 0;

    // ------------------------------------------------------------------
    // 每类自定义字符集（空串 = 默认 A-Z / a-z / 0-9）
    // ------------------------------------------------------------------

    /** 非空时替换默认大写字母集（按字符去重）。 */
    public String customUpperChars = "";
    /** 非空时替换默认小写字母集（按字符去重）。 */
    public String customLowerChars = "";
    /** 非空时替换默认数字集（按字符去重）。 */
    public String customDigitChars = "";

    // ------------------------------------------------------------------
    // 密码短语模式
    // ------------------------------------------------------------------

    /** 短语模式：忽略 length / 各类数量 / 必须字符等规则，改用随机单词短语。 */
    public boolean passphrase = false;
    /** 短语词数（2..10）。 */
    public int phraseWords = 4;
    /** 短语分隔符：允许 ""、"-"、"."、"_"、" "。 */
    public String phraseSeparator = "-";
    /** 每个单词首字母大写。 */
    public boolean phraseCapitalize = true;
    /** 短语末尾追加一个随机数字。 */
    public boolean phraseAddNumber = false;

    @Override
    public Config clone() {
        try {
            return (Config) super.clone();
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }
}
