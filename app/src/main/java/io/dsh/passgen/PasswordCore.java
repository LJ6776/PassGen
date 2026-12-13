package io.dsh.passgen;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 随机密码生成核心。纯 Java，不依赖 Android，Java 11 兼容。
 *
 * <p>generate 使用 SecureRandom.nextInt(bound)，无取模偏差；生成过程只读 Config，
 * 不会修改调用方传入的配置对象。</p>
 */
public final class PasswordCore {

    public static final String VERSION = "1.2";
    public static final String DEFAULT_SYMBOLS = "!@#$%^&*()-_=+[]{};:,.<>?/~";
    public static final String AMBIGUOUS_CHARS = "0OoIl1|`'\";:,.()[]{}<>/\\~";
    public static final int MIN_LENGTH = 2;
    public static final int MAX_LENGTH = 100;
    public static final int MAX_COUNT = 50;

    private static final String UPPER_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String LOWER_CHARS = "abcdefghijklmnopqrstuvwxyz";
    private static final String DIGIT_CHARS = "0123456789";

    /** 生成失败时的最大重试次数。 */
    private static final int MAX_ATTEMPTS = 5000;

    /** 生成互不相同密码时，每个位置最多尝试的次数。 */
    private static final int UNIQUE_ATTEMPTS_PER_SLOT = 300;

    /** 生成互不相同密码时的整体尝试总上限，防止极端配置卡死。 */
    private static final long UNIQUE_MAX_ATTEMPTS = 200000L;

    private static final int CAT_UPPER = 0;
    private static final int CAT_LOWER = 1;
    private static final int CAT_DIGIT = 2;
    private static final int CAT_SYMBOL = 3;

    private static final Set<Character> UPPER_SET = toSet(UPPER_CHARS);
    private static final Set<Character> LOWER_SET = toSet(LOWER_CHARS);
    private static final Set<Character> DIGIT_SET = toSet(DIGIT_CHARS);

    private PasswordCore() {
    }

    // ------------------------------------------------------------------
    // 基础工具
    // ------------------------------------------------------------------

    private static String s(String value) {
        return value == null ? "" : value;
    }

    private static Set<Character> toSet(String text) {
        Set<Character> set = new LinkedHashSet<Character>();
        String v = s(text);
        for (int i = 0; i < v.length(); i++) {
            set.add(Character.valueOf(v.charAt(i)));
        }
        return set;
    }

    private static String dedupe(String text) {
        Set<Character> set = toSet(text);
        StringBuilder sb = new StringBuilder(set.size());
        for (Character ch : set) {
            sb.append(ch.charValue());
        }
        return sb.toString();
    }

    /** requiredEntries 的解析结果；errorEntry 非 null 表示该条目格式非法。 */
    private static final class EntriesResult {
        final Map<Character, Long> counts = new LinkedHashMap<Character, Long>();
        String errorEntry = null;
    }

    /** 解析 "A=2;b=1;!=1"：按 ';' 分隔、条目两端空白忽略、同字符合并求和。 */
    private static EntriesResult parseEntries(String text) {
        EntriesResult result = new EntriesResult();
        String[] parts = s(text).split(";", -1);
        for (int i = 0; i < parts.length; i++) {
            String entry = parts[i].trim();
            if (entry.isEmpty()) {
                continue;
            }
            int eq = entry.indexOf('=');
            Long count = null;
            String key = "";
            if (eq >= 0) {
                key = entry.substring(0, eq).trim();
                String num = entry.substring(eq + 1).trim();
                if (key.length() == 1) {
                    count = parsePositiveLong(num);
                }
            }
            if (count == null) {
                result.errorEntry = entry;
                return result;
            }
            Character ch = Character.valueOf(key.charAt(0));
            Long prev = result.counts.get(ch);
            long total = (prev == null ? 0L : prev.longValue()) + count.longValue();
            if (total > 1000000000000L) {
                total = 1000000000000L;
            }
            result.counts.put(ch, Long.valueOf(total));
        }
        return result;
    }

    /** 十进制正整数（只接受 0-9，>=1，最多 18 位）；非法返回 null。 */
    private static Long parsePositiveLong(String v) {
        if (v == null || v.isEmpty() || v.length() > 18) {
            return null;
        }
        long n = 0L;
        for (int i = 0; i < v.length(); i++) {
            char ch = v.charAt(i);
            if (ch < '0' || ch > '9') {
                return null;
            }
            n = n * 10 + (ch - '0');
        }
        return n >= 1L ? Long.valueOf(n) : null;
    }

    private static Map<Character, Long> entryCountsOrEmpty(Config c) {
        EntriesResult entries = parseEntries(c.requiredEntries);
        if (entries.errorEntry != null) {
            return new LinkedHashMap<Character, Long>();
        }
        return entries.counts;
    }

    private static Set<Character> symbolSet(Config c) {
        if (c == null) {
            return toSet(DEFAULT_SYMBOLS);
        }
        String custom = s(c.customSymbols);
        return toSet(custom.isEmpty() ? DEFAULT_SYMBOLS : custom);
    }

    /** 大写类字符集：customUpperChars 非空时使用其去重字符，否则 A-Z。 */
    private static Set<Character> upperSet(Config c) {
        if (c == null) {
            return UPPER_SET;
        }
        String custom = s(c.customUpperChars);
        return custom.isEmpty() ? UPPER_SET : toSet(custom);
    }

    /** 小写类字符集：customLowerChars 非空时使用其去重字符，否则 a-z。 */
    private static Set<Character> lowerSet(Config c) {
        if (c == null) {
            return LOWER_SET;
        }
        String custom = s(c.customLowerChars);
        return custom.isEmpty() ? LOWER_SET : toSet(custom);
    }

    /** 数字类字符集：customDigitChars 非空时使用其去重字符，否则 0-9。 */
    private static Set<Character> digitSet(Config c) {
        if (c == null) {
            return DIGIT_SET;
        }
        String custom = s(c.customDigitChars);
        return custom.isEmpty() ? DIGIT_SET : toSet(custom);
    }

    private static Set<Character> excludedSet(Config c) {
        Set<Character> ex = toSet(c.excludeChars);
        if (c.excludeAmbiguous) {
            ex.addAll(toSet(AMBIGUOUS_CHARS));
        }
        return ex;
    }

    private static boolean isAsciiLetter(char ch) {
        return (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z');
    }

    private static boolean isDigitChar(char ch) {
        return ch >= '0' && ch <= '9';
    }

    /** 判断字符是否满足末位类型约束：0 字母；1 数字；2 符号（非字母非数字）。 */
    private static boolean matchesLastType(char ch, int lastCharType) {
        if (lastCharType == 0) {
            return isAsciiLetter(ch);
        }
        if (lastCharType == 1) {
            return isDigitChar(ch);
        }
        if (lastCharType == 2) {
            return !isAsciiLetter(ch) && !isDigitChar(ch);
        }
        return true;
    }

    /** 短语分隔符只允许空串、"-"、"."、"_"、" "（且长度不超过 3）。 */
    private static boolean isValidPhraseSeparator(String separator) {
        String sep = s(separator);
        if (sep.length() > 3) {
            return false;
        }
        return sep.isEmpty() || "-".equals(sep) || ".".equals(sep)
                || "_".equals(sep) || " ".equals(sep);
    }

    /** 返回字符所属类别（0 大写 / 1 小写 / 2 数字 / 3 符号），不属于任何启用类别时返回 -1。 */
    private static int categoryOf(char ch, Config c) {
        if (c.useUpper && upperSet(c).contains(Character.valueOf(ch))) {
            return CAT_UPPER;
        }
        if (c.useLower && lowerSet(c).contains(Character.valueOf(ch))) {
            return CAT_LOWER;
        }
        if (c.useDigits && digitSet(c).contains(Character.valueOf(ch))) {
            return CAT_DIGIT;
        }
        if (c.useSymbols && symbolSet(c).contains(Character.valueOf(ch))) {
            return CAT_SYMBOL;
        }
        return -1;
    }

    private static int minValue(Config c, int t) {
        if (t == CAT_UPPER) {
            return c.minUpper;
        }
        if (t == CAT_LOWER) {
            return c.minLower;
        }
        if (t == CAT_DIGIT) {
            return c.minDigits;
        }
        return c.minSymbols;
    }

    private static int fixedValue(Config c, int t) {
        if (t == CAT_UPPER) {
            return c.fixedUpper;
        }
        if (t == CAT_LOWER) {
            return c.fixedLower;
        }
        if (t == CAT_DIGIT) {
            return c.fixedDigits;
        }
        return c.fixedSymbols;
    }

    /** 该类实际需要补足的目标数量：min 与 fixed 取大，fixed=-1 表示未设置。 */
    private static int targetCount(Config c, int t) {
        int fixed = fixedValue(c, t);
        int min = minValue(c, t);
        if (fixed >= 0 && fixed > min) {
            return fixed;
        }
        return min;
    }

    // ------------------------------------------------------------------
    // 字符池
    // ------------------------------------------------------------------

    /** 可用字符：启用类别 + extraChars + required 强制字符，再去掉排除字符。 */
    public static List<Character> pool(Config c) {
        List<Character> result = new ArrayList<Character>();
        if (c == null) {
            return result;
        }
        Set<Character> set = new LinkedHashSet<Character>();
        if (c.useUpper) {
            set.addAll(upperSet(c));
        }
        if (c.useLower) {
            set.addAll(lowerSet(c));
        }
        if (c.useDigits) {
            set.addAll(digitSet(c));
        }
        if (c.useSymbols) {
            set.addAll(symbolSet(c));
        }
        String extra = s(c.extraChars);
        for (int i = 0; i < extra.length(); i++) {
            set.add(Character.valueOf(extra.charAt(i)));
        }
        Set<Character> excluded = excludedSet(c);
        set.removeAll(excluded);
        String required = dedupe(c.requiredChars);
        for (int i = 0; i < required.length(); i++) {
            char ch = required.charAt(i);
            if (!excluded.contains(Character.valueOf(ch))) {
                set.add(Character.valueOf(ch));
            }
        }
        Map<Character, Long> entries = entryCountsOrEmpty(c);
        for (Character ch : entries.keySet()) {
            if (!excluded.contains(ch)) {
                set.add(ch);
            }
        }
        result.addAll(set);
        return result;
    }

    public static int poolSize(Config c) {
        return pool(c).size();
    }

    // ------------------------------------------------------------------
    // 校验
    // ------------------------------------------------------------------

    /** 满足所有最少数量 / 固定数量 / 必须字符约束所需要的固定位数（用于可行性判定）。 */
    private static long mandatoryCount(Config c) {
        String required = dedupe(c.requiredChars);
        int each = Math.max(1, c.requiredEach);
        long total = (long) required.length() * each;
        Map<Character, Long> entries = entryCountsOrEmpty(c);
        for (Long n : entries.values()) {
            total += n.longValue();
        }
        for (int t = 0; t < 4; t++) {
            int target = targetCount(c, t);
            if (target <= 0) {
                continue;
            }
            long have = 0L;
            for (int i = 0; i < required.length(); i++) {
                if (categoryOf(required.charAt(i), c) == t) {
                    have += each;
                }
            }
            for (Map.Entry<Character, Long> entry : entries.entrySet()) {
                if (categoryOf(entry.getKey().charValue(), c) == t) {
                    have += entry.getValue().longValue();
                }
            }
            long deficit = target - have;
            if (deficit > 0) {
                total += deficit;
            }
        }
        return total;
    }

    /**
     * 固定占用的最少位数：必须字符 × requiredEach + 各类最少/固定数量的补足位数
     * （必须字符计入其所属类别）。null 返回 0。
     *
     * <p>供 UI 计算「剩余随机位数」= cfg.length - mandatorySlots(cfg)。</p>
     */
    public static int mandatorySlots(Config c) {
        if (c == null) {
            return 0;
        }
        long value = mandatoryCount(c);
        if (value <= 0L) {
            return 0;
        }
        if (value > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) value;
    }

    /** 返回 null 表示配置合法；否则返回可直接 Toast 的中文错误信息。 */
    public static String validate(Config c) {
        if (c == null) {
            return "配置不能为空";
        }
        // 短语模式：只校验词数与分隔符，其它规则（长度 / 数量 / 固定数量 / 必须字符）全部跳过。
        if (c.passphrase) {
            if (c.phraseWords < 2 || c.phraseWords > 10) {
                return "密码短语的词数需在 2 到 10 之间";
            }
            if (!isValidPhraseSeparator(s(c.phraseSeparator))) {
                return "密码短语分隔符只能是空串、\"-\"、\".\"、\"_\" 或空格";
            }
            return null;
        }
        EntriesResult entries = parseEntries(c.requiredEntries);
        if (entries.errorEntry != null) {
            return "必须包含的字符格式不正确：" + entries.errorEntry;
        }
        // 位置规则 / 重复上限的基础参数
        if (c.lastCharType < -1 || c.lastCharType > 2) {
            return "末位字符类型只能是 -1（不限）、0（字母）、1（数字）或 2（符号）";
        }
        if (c.firstLastDifferent && c.length < 2) {
            return "「首尾字符不能相同」要求密码长度至少 2 位";
        }
        if (c.maxCharRepeat < 0) {
            return "每字符最多重复次数不能为负数（0 表示不限）";
        }
        Set<Character> excluded = excludedSet(c);
        String required = dedupe(c.requiredChars);
        int each = Math.max(1, c.requiredEach);

        // 1. 必须字符与排除规则冲突
        for (int i = 0; i < required.length(); i++) {
            char ch = required.charAt(i);
            if (excluded.contains(Character.valueOf(ch))) {
                return "必须包含的字符「" + ch + "」与排除规则冲突";
            }
        }
        for (Map.Entry<Character, Long> entry : entries.counts.entrySet()) {
            char ch = entry.getKey().charValue();
            if (excluded.contains(Character.valueOf(ch))) {
                return "必须包含的字符「" + ch + "」与排除规则冲突";
            }
        }

        // 2. 长度 / 数量
        if (c.length < MIN_LENGTH || c.length > MAX_LENGTH) {
            return "密码长度需在 " + MIN_LENGTH + " 到 " + MAX_LENGTH + " 之间";
        }
        if (c.count < 1 || c.count > MAX_COUNT) {
            return "生成数量需在 1 到 " + MAX_COUNT + " 之间";
        }

        // 3. 固定数量参数
        if (c.fixedUpper < -1 || c.fixedLower < -1 || c.fixedDigits < -1 || c.fixedSymbols < -1) {
            return "各类字符的固定数量不能小于 -1（-1 表示未设置）";
        }
        if (c.fixedUpper > 0 && !c.useUpper) {
            return "固定大写数量为 " + c.fixedUpper + "，但未启用大写字母";
        }
        if (c.fixedLower > 0 && !c.useLower) {
            return "固定小写数量为 " + c.fixedLower + "，但未启用小写字母";
        }
        if (c.fixedDigits > 0 && !c.useDigits) {
            return "固定数字数量为 " + c.fixedDigits + "，但未启用数字";
        }
        if (c.fixedSymbols > 0 && !c.useSymbols) {
            return "固定符号数量为 " + c.fixedSymbols + "，但未启用符号";
        }
        int fixedSum = Math.max(0, c.fixedUpper) + Math.max(0, c.fixedLower)
                + Math.max(0, c.fixedDigits) + Math.max(0, c.fixedSymbols);
        if (fixedSum > c.length) {
            return "各类字符固定数量之和（" + fixedSum + "）超过密码长度 " + c.length;
        }
        if (c.maxCharRepeat > 0) {
            String[] fixedNames = new String[] {"大写字母", "小写字母", "数字", "符号"};
            int[] fixedValues = new int[] {c.fixedUpper, c.fixedLower, c.fixedDigits, c.fixedSymbols};
            boolean[] fixedEnabled = new boolean[] {c.useUpper, c.useLower, c.useDigits, c.useSymbols};
            for (int t = 0; t < 4; t++) {
                if (fixedEnabled[t] && fixedValues[t] > c.maxCharRepeat) {
                    return "固定" + fixedNames[t] + "数量为 " + fixedValues[t]
                            + "，超过每字符最多重复次数 " + c.maxCharRepeat;
                }
            }
        }

        // 4. 最少数量参数
        if (c.minUpper < 0 || c.minLower < 0 || c.minDigits < 0 || c.minSymbols < 0) {
            return "各类字符的最少出现次数不能为负数";
        }
        if (c.minUpper > 0 && !c.useUpper) {
            return "要求大写字母至少出现 " + c.minUpper + " 次，但未启用大写字母";
        }
        if (c.minLower > 0 && !c.useLower) {
            return "要求小写字母至少出现 " + c.minLower + " 次，但未启用小写字母";
        }
        if (c.minDigits > 0 && !c.useDigits) {
            return "要求数字至少出现 " + c.minDigits + " 次，但未启用数字";
        }
        if (c.minSymbols > 0 && !c.useSymbols) {
            return "要求符号至少出现 " + c.minSymbols + " 次，但未启用符号";
        }
        int minSum = c.minUpper + c.minLower + c.minDigits + c.minSymbols;
        if (minSum > c.length) {
            return "各类字符最少出现次数之和（" + minSum + "）超过密码长度 " + c.length;
        }

        // 4. 至少要有一类可用字符来源
        boolean noSource = !c.useUpper && !c.useLower && !c.useDigits && !c.useSymbols
                && s(c.extraChars).isEmpty() && required.isEmpty() && entries.counts.isEmpty();
        if (noSource) {
            return "至少需要启用一类字符，或填写额外字符 / 必须包含字符";
        }

        // 5. 必须包含字符的数量约束
        int reqCount = required.length();
        if (reqCount > 0 && (long) reqCount * each > c.length) {
            return "必须包含字符共 " + reqCount + " 个、每个至少出现 " + each
                    + " 次，需要 " + (reqCount * each) + " 位，超过密码长度 " + c.length;
        }
        if (c.noAnyRepeat && reqCount > 0 && each > 1) {
            return "「整串字符不重复」与「每个必须字符至少出现 " + each + " 次」冲突";
        }
        if (c.noAdjacentRepeat && reqCount > 0 && each > (c.length + 1) / 2) {
            return "「禁止相邻字符重复」与必须字符至少出现 " + each + " 次冲突（长度 "
                    + c.length + " 最多允许相邻分散 " + ((c.length + 1) / 2) + " 次）";
        }
        for (Map.Entry<Character, Long> entry : entries.counts.entrySet()) {
            char ch = entry.getKey().charValue();
            long count = entry.getValue().longValue();
            if (c.noAnyRepeat && count > 1L) {
                return "「整串字符不重复」与必须包含字符「" + ch + "」需要出现 "
                        + count + " 次冲突";
            }
            if (c.noAdjacentRepeat && count > (long) (c.length + 1) / 2) {
                return "「禁止相邻字符重复」与必须包含字符「" + ch + "」需要出现 "
                        + count + " 次冲突";
            }
        }
        long mandatory = mandatoryCount(c);
        if (mandatory > c.length) {
            return "必须包含字符与各类最少/固定数量至少需要 " + mandatory
                    + " 位，超过密码长度 " + c.length;
        }

        // 6. 字符池与去重类约束
        List<Character> poolChars = pool(c);
        int poolSize = poolChars.size();
        if (poolSize == 0) {
            return "可用字符池为空，请检查排除规则";
        }
        // 末位字符类型必须有可用字符
        if (c.lastCharType >= 0) {
            boolean lastTypeAvailable = false;
            for (int i = 0; i < poolSize; i++) {
                if (matchesLastType(poolChars.get(i).charValue(), c.lastCharType)) {
                    lastTypeAvailable = true;
                    break;
                }
            }
            if (!lastTypeAvailable) {
                String[] typeNames = new String[] {"字母", "数字", "符号"};
                return "「末位必须是" + typeNames[c.lastCharType] + "」需要可用"
                        + typeNames[c.lastCharType] + "，但字符池中没有" + typeNames[c.lastCharType];
            }
        }
        if (c.noAnyRepeat && c.length > poolSize) {
            return "「整串字符不重复」要求长度不超过可用字符数（当前可用 " + poolSize + " 个）";
        }
        if (c.noAdjacentRepeat && c.length >= 2 && poolSize < 2) {
            return "「禁止相邻字符重复」至少需要 2 个可用字符（当前可用 " + poolSize + " 个）";
        }

        // 7. 首位字母
        if (c.firstMustBeLetter) {
            boolean poolHasLetter = false;
            for (int i = 0; i < poolSize; i++) {
                if (isAsciiLetter(poolChars.get(i).charValue())) {
                    poolHasLetter = true;
                    break;
                }
            }
            if (!poolHasLetter) {
                return "「首位必须是字母」需要可用字母，但字符池中没有字母";
            }
            boolean reqHasLetter = false;
            for (int i = 0; i < required.length(); i++) {
                if (isAsciiLetter(required.charAt(i))) {
                    reqHasLetter = true;
                    break;
                }
            }
            if (!reqHasLetter) {
                for (Character ch : entries.counts.keySet()) {
                    if (isAsciiLetter(ch.charValue())) {
                        reqHasLetter = true;
                        break;
                    }
                }
            }
            boolean classesForceLetter = targetCount(c, CAT_UPPER) > 0
                    || targetCount(c, CAT_LOWER) > 0;
            if (!reqHasLetter && !classesForceLetter && mandatory >= c.length) {
                return "「首位必须是字母」无法满足：其它约束已占满密码长度，且没有字母来源";
            }
        }

        // 8. 各类别可用字符是否足够
        String[] names = new String[] {"大写字母", "小写字母", "数字", "符号"};
        for (int t = 0; t < 4; t++) {
            int target = targetCount(c, t);
            if (target <= 0) {
                continue;
            }
            int avail = 0;
            for (int i = 0; i < poolSize; i++) {
                if (categoryOf(poolChars.get(i).charValue(), c) == t) {
                    avail++;
                }
            }
            if (avail == 0) {
                return "要求" + names[t] + "至少出现 " + target + " 次，但可用字符池中没有" + names[t];
            }
            if (c.noAnyRepeat && avail < target) {
                return "「整串字符不重复」下" + names[t] + "只有 " + avail
                        + " 个可用字符，无法至少出现 " + target + " 次";
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // 生成
    // ------------------------------------------------------------------

    /** 生成 c.count 组密码；配置非法时抛出 IllegalArgumentException(validate 的信息)。 */
    public static List<String> generate(Config c) {
        String error = validate(c);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        SecureRandom rnd = new SecureRandom();
        List<String> result = new ArrayList<String>(c.count);
        for (int i = 0; i < c.count; i++) {
            result.add(generateOne(c, rnd));
        }
        return result;
    }

    /**
     * 生成 c.count 个互不相同的密码；可用组合不足时返回已生成的较少数量（不抛异常）。
     *
     * <p>每个位置最多尝试 {@link #UNIQUE_ATTEMPTS_PER_SLOT} 次去找不重复的密码；
     * 整体尝试次数不超过 {@link #UNIQUE_MAX_ATTEMPTS}。配置非法时仍抛
     * IllegalArgumentException(validate 的信息)。</p>
     */
    public static List<String> generateUnique(Config c) {
        String error = validate(c);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        SecureRandom rnd = new SecureRandom();
        List<String> result = new ArrayList<String>(c.count);
        Set<String> used = new LinkedHashSet<String>();
        long totalAttempts = 0L;
        for (int i = 0; i < c.count; i++) {
            boolean added = false;
            for (int attempt = 0; attempt < UNIQUE_ATTEMPTS_PER_SLOT; attempt++) {
                if (totalAttempts >= UNIQUE_MAX_ATTEMPTS) {
                    return result;
                }
                totalAttempts++;
                String password = generateOne(c, rnd);
                if (used.add(password)) {
                    result.add(password);
                    added = true;
                    break;
                }
            }
            if (!added) {
                // 连续多次都只能生成已有密码，认为组合空间已耗尽。
                return result;
            }
        }
        return result;
    }

    /** 短语单词表长度（供测试与 UI 展示；熵计算也用它）。 */
    public static int wordListSize() {
        return WordList.wordListSize();
    }

    /**
     * 生成一条密码短语：phraseWords 个随机单词以 phraseSeparator 连接；
     * phraseCapitalize 时每个单词首字母大写；phraseAddNumber 时末尾追加随机 0-9 数字。
     */
    private static String generatePhrase(Config c, SecureRandom rnd) {
        int size = WordList.wordListSize();
        if (size <= 0) {
            throw new IllegalStateException("单词表为空，无法生成密码短语");
        }
        int words = c.phraseWords;
        String separator = s(c.phraseSeparator);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words; i++) {
            if (i > 0) {
                sb.append(separator);
            }
            String word = WordList.WORDS[rnd.nextInt(size)];
            if (c.phraseCapitalize && !word.isEmpty()) {
                sb.append(Character.toUpperCase(word.charAt(0)));
                sb.append(word, 1, word.length());
            } else {
                sb.append(word);
            }
        }
        if (c.phraseAddNumber) {
            sb.append((char) ('0' + rnd.nextInt(10)));
        }
        return sb.toString();
    }

    /** 生成一组密码；配置非法时抛出 IllegalArgumentException，约束过严无法满足时抛出 IllegalStateException。 */
    public static String generateOne(Config c, SecureRandom rnd) {
        String error = validate(c);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        SecureRandom random = rnd == null ? new SecureRandom() : rnd;
        if (c.passphrase) {
            return generatePhrase(c, random);
        }
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String password = tryGenerate(c, random);
            if (password != null) {
                return password;
            }
        }
        throw new IllegalStateException("约束过严，无法生成，请放宽条件");
    }

    private static String tryGenerate(Config c, SecureRandom rnd) {
        List<Character> poolChars = pool(c);
        int n = c.length;
        String required = dedupe(c.requiredChars);
        int each = Math.max(1, c.requiredEach);
        int repeatLimit = c.maxCharRepeat > 0 ? c.maxCharRepeat : 0;

        List<Character> chars = new ArrayList<Character>(n);
        Map<Character, Integer> counts = new LinkedHashMap<Character, Integer>();
        for (int i = 0; i < required.length(); i++) {
            char ch = required.charAt(i);
            for (int k = 0; k < each; k++) {
                if (repeatLimit > 0 && countOfChar(counts, ch) >= repeatLimit) {
                    return null;
                }
                chars.add(Character.valueOf(ch));
                incCount(counts, ch);
            }
        }
        Map<Character, Long> entries = entryCountsOrEmpty(c);
        for (Map.Entry<Character, Long> entry : entries.entrySet()) {
            char ch = entry.getKey().charValue();
            long count = entry.getValue().longValue();
            if (count > n) {
                return null;
            }
            for (long k = 0; k < count; k++) {
                if (repeatLimit > 0 && countOfChar(counts, ch) >= repeatLimit) {
                    return null;
                }
                chars.add(Character.valueOf(ch));
                incCount(counts, ch);
            }
        }
        if (chars.size() > n) {
            return null;
        }

        // 先补足各类别的固定数量 / 最少出现次数（必须字符已计入其所属类别）
        for (int t = 0; t < 4; t++) {
            int need = targetCount(c, t);
            if (need <= 0) {
                continue;
            }
            int have = 0;
            for (int i = 0; i < chars.size(); i++) {
                if (categoryOf(chars.get(i).charValue(), c) == t) {
                    have++;
                }
            }
            int deficit = need - have;
            if (deficit <= 0) {
                continue;
            }
            List<Character> cands = new ArrayList<Character>();
            for (int i = 0; i < poolChars.size(); i++) {
                char ch = poolChars.get(i).charValue();
                if (categoryOf(ch, c) == t) {
                    cands.add(Character.valueOf(ch));
                }
            }
            if (cands.isEmpty()) {
                return null;
            }
            for (int k = 0; k < deficit; k++) {
                if (chars.size() >= n) {
                    return null;
                }
                Character pick;
                if (c.noAnyRepeat) {
                    pick = pickUnused(cands, chars, rnd);
                } else if (repeatLimit > 0) {
                    pick = pickCapped(cands, counts, repeatLimit, rnd);
                } else {
                    pick = cands.get(rnd.nextInt(cands.size()));
                }
                if (pick == null) {
                    return null;
                }
                chars.add(pick);
                incCount(counts, pick.charValue());
            }
        }

        // 首位必须是字母：保证候选里至少有一个字母
        if (c.firstMustBeLetter) {
            boolean hasLetter = false;
            for (int i = 0; i < chars.size(); i++) {
                if (isAsciiLetter(chars.get(i).charValue())) {
                    hasLetter = true;
                    break;
                }
            }
            if (!hasLetter && chars.size() < n) {
                List<Character> letters = new ArrayList<Character>();
                for (int i = 0; i < poolChars.size(); i++) {
                    if (isAsciiLetter(poolChars.get(i).charValue())) {
                        letters.add(poolChars.get(i));
                    }
                }
                if (letters.isEmpty()) {
                    return null;
                }
                Character pick;
                if (c.noAnyRepeat) {
                    pick = pickUnused(letters, chars, rnd);
                } else if (repeatLimit > 0) {
                    pick = pickCapped(letters, counts, repeatLimit, rnd);
                } else {
                    pick = letters.get(rnd.nextInt(letters.size()));
                }
                if (pick == null) {
                    return null;
                }
                chars.add(pick);
                incCount(counts, pick.charValue());
            }
        }

        // 随机填充剩余位数（maxCharRepeat > 0 时不能选会超上限的字符）
        while (chars.size() < n) {
            Character pick;
            if (c.noAnyRepeat) {
                pick = pickUnused(poolChars, chars, rnd);
            } else if (repeatLimit > 0) {
                pick = pickCapped(poolChars, counts, repeatLimit, rnd);
            } else {
                pick = poolChars.get(rnd.nextInt(poolChars.size()));
            }
            if (pick == null) {
                return null;
            }
            chars.add(pick);
            incCount(counts, pick.charValue());
        }
        return arrange(c, chars, rnd);
    }

    private static int countOfChar(Map<Character, Integer> counts, char ch) {
        Integer value = counts.get(Character.valueOf(ch));
        return value == null ? 0 : value.intValue();
    }

    private static void incCount(Map<Character, Integer> counts, char ch) {
        Character key = Character.valueOf(ch);
        Integer value = counts.get(key);
        counts.put(key, Integer.valueOf(value == null ? 1 : value.intValue() + 1));
    }

    /** 从候选里随机挑一个「当前出现次数还没到上限」的字符；没有可用的返回 null。 */
    private static Character pickCapped(List<Character> cands, Map<Character, Integer> counts,
            int limit, SecureRandom rnd) {
        List<Character> free = new ArrayList<Character>(cands.size());
        for (int i = 0; i < cands.size(); i++) {
            Character ch = cands.get(i);
            Integer value = counts.get(ch);
            if (value == null || value.intValue() < limit) {
                free.add(ch);
            }
        }
        if (free.isEmpty()) {
            return null;
        }
        return free.get(rnd.nextInt(free.size()));
    }

    /** 从候选里随机挑一个当前还没用过的字符（用于「整串字符不重复」）。 */
    private static Character pickUnused(List<Character> cands, List<Character> used, SecureRandom rnd) {
        List<Character> free = new ArrayList<Character>(cands.size());
        for (int i = 0; i < cands.size(); i++) {
            Character ch = cands.get(i);
            if (!used.contains(ch)) {
                free.add(ch);
            }
        }
        if (free.isEmpty()) {
            return null;
        }
        return free.get(rnd.nextInt(free.size()));
    }

    /**
     * 把字符多重集重排成满足「禁止相邻重复」「首位字母」「末位字符类型」「首尾不同」的序列。
     * 用带可行性剪枝的加权随机贪心；失败返回 null 由上层重试。
     */
    private static String arrange(Config c, List<Character> chars, SecureRandom rnd) {
        int n = chars.size();
        List<Character> distinct = new ArrayList<Character>();
        List<Integer> countList = new ArrayList<Integer>();
        for (int i = 0; i < n; i++) {
            Character ch = chars.get(i);
            int idx = distinct.indexOf(ch);
            if (idx < 0) {
                distinct.add(ch);
                countList.add(Integer.valueOf(1));
            } else {
                countList.set(idx, Integer.valueOf(countList.get(idx).intValue() + 1));
            }
        }
        int m = distinct.size();
        int[] left = new int[m];
        int limit = (n + 1) / 2;
        for (int i = 0; i < m; i++) {
            left[i] = countList.get(i).intValue();
            if (c.noAdjacentRepeat && left[i] > limit) {
                return null;
            }
        }
        char[] out = new char[n];
        int[] candidates = new int[m];
        char prev = '\0';
        for (int pos = 0; pos < n; pos++) {
            int candCount = 0;
            for (int i = 0; i < m; i++) {
                if (left[i] <= 0) {
                    continue;
                }
                char ch = distinct.get(i).charValue();
                if (c.noAdjacentRepeat && ch == prev) {
                    continue;
                }
                if (pos == 0 && c.firstMustBeLetter && !isAsciiLetter(ch)) {
                    continue;
                }
                if (pos == n - 1) {
                    if (c.lastCharType >= 0 && !matchesLastType(ch, c.lastCharType)) {
                        continue;
                    }
                    if (c.firstLastDifferent && n >= 2 && ch == out[0]) {
                        continue;
                    }
                }
                candidates[candCount++] = i;
            }
            if (candCount == 0) {
                return null;
            }
            int chosen = -1;
            if (!c.noAdjacentRepeat) {
                int total = 0;
                for (int k = 0; k < candCount; k++) {
                    total += left[candidates[k]];
                }
                int r = rnd.nextInt(total);
                int acc = 0;
                for (int k = 0; k < candCount; k++) {
                    acc += left[candidates[k]];
                    if (r < acc) {
                        chosen = candidates[k];
                        break;
                    }
                }
                if (chosen < 0) {
                    chosen = candidates[0];
                }
            } else {
                int[] feasible = new int[candCount];
                int[] feasibleWeight = new int[candCount];
                int feasibleCount = 0;
                int totalWeight = 0;
                for (int k = 0; k < candCount; k++) {
                    int idx = candidates[k];
                    if (feasibleAfter(left, idx, m)) {
                        feasible[feasibleCount] = idx;
                        feasibleWeight[feasibleCount] = left[idx];
                        totalWeight += left[idx];
                        feasibleCount++;
                    }
                }
                if (feasibleCount == 0) {
                    feasibleCount = candCount;
                    totalWeight = 0;
                    for (int k = 0; k < candCount; k++) {
                        feasible[k] = candidates[k];
                        feasibleWeight[k] = left[candidates[k]];
                        totalWeight += left[candidates[k]];
                    }
                }
                if (totalWeight <= 0) {
                    return null;
                }
                int r = rnd.nextInt(totalWeight);
                int acc = 0;
                for (int k = 0; k < feasibleCount; k++) {
                    acc += feasibleWeight[k];
                    if (r < acc) {
                        chosen = feasible[k];
                        break;
                    }
                }
                if (chosen < 0) {
                    chosen = feasible[feasibleCount - 1];
                }
            }
            out[pos] = distinct.get(chosen).charValue();
            left[chosen]--;
            prev = out[pos];
        }
        // 防御性校验：极端约束下贪心可能排不出满足全部位置规则的序列，交给上层重试。
        if (c.firstLastDifferent && n >= 2 && out[0] == out[n - 1]) {
            return null;
        }
        if (c.lastCharType >= 0 && !matchesLastType(out[n - 1], c.lastCharType)) {
            return null;
        }
        if (c.maxCharRepeat > 0) {
            Map<Character, Integer> verify = new LinkedHashMap<Character, Integer>();
            for (int i = 0; i < n; i++) {
                incCount(verify, out[i]);
            }
            for (Integer value : verify.values()) {
                if (value.intValue() > c.maxCharRepeat) {
                    return null;
                }
            }
        }
        if (c.noAnyRepeat) {
            Set<Character> used = new LinkedHashSet<Character>();
            for (int i = 0; i < n; i++) {
                if (!used.add(Character.valueOf(out[i]))) {
                    return null;
                }
            }
        }
        return new String(out);
    }

    /** 剪枝：用掉 chosen 之后，剩余字符仍能排成「无相邻重复」的序列（必要条件）。 */
    private static boolean feasibleAfter(int[] left, int chosenIdx, int m) {
        int totalRemaining = 0;
        int maxRemaining = 0;
        for (int i = 0; i < m; i++) {
            int v = left[i] - (i == chosenIdx ? 1 : 0);
            if (v <= 0) {
                continue;
            }
            totalRemaining += v;
            if (v > maxRemaining) {
                maxRemaining = v;
            }
        }
        if (totalRemaining == 0) {
            return true;
        }
        return maxRemaining <= (totalRemaining + 1) / 2;
    }

    // ------------------------------------------------------------------
    // 熵
    // ------------------------------------------------------------------

    private static double log2(double v) {
        return Math.log(v) / Math.log(2.0);
    }

    /** 理论熵（位），保留一位小数。短语模式按单词表大小与词数估算。 */
    public static double entropyBits(Config c) {
        if (c == null) {
            return 0.0;
        }
        if (c.passphrase) {
            int size = wordListSize();
            if (size <= 0) {
                return 0.0;
            }
            double bits = c.phraseWords * log2(size);
            if (c.phraseAddNumber) {
                bits += 3.32;
            }
            return Math.round(bits * 10.0) / 10.0;
        }
        int size = poolSize(c);
        if (size <= 0) {
            return 0.0;
        }
        double bits;
        if (c.noAnyRepeat) {
            if (c.length > size) {
                return 0.0;
            }
            bits = 0.0;
            for (int i = 0; i < c.length; i++) {
                bits += log2(size - i);
            }
        } else {
            bits = c.length * log2(size);
        }
        return Math.round(bits * 10.0) / 10.0;
    }

    /** 强度标签：<28 很弱，<36 弱，<60 中等，<128 强，否则 很强。 */
    public static String strengthLabel(double bits) {
        if (bits < 28) {
            return "很弱";
        }
        if (bits < 36) {
            return "弱";
        }
        if (bits < 60) {
            return "中等";
        }
        if (bits < 128) {
            return "强";
        }
        return "很强";
    }
}
