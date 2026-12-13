import io.dsh.passgen.Config;
import io.dsh.passgen.PasswordCore;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * PasswordCore 的自断言测试，不依赖 JUnit。
 * 全部通过时打印统计并 exit 0；有失败时打印失败项并 exit 1。
 */
public final class PasswordCoreTest {

    private static final SecureRandom RND = new SecureRandom();

    private static int checks = 0;
    private static int failures = 0;

    public static void main(String[] args) {
        long start = System.nanoTime();
        testDefaults();
        testDigitsOnly();
        testSymbolsOnly();
        testCustomSymbols();
        testExtraChars();
        testExcludeAmbiguous();
        testExcludeChars();
        testNoAdjacentRepeat();
        testNoAnyRepeat();
        testFirstMustBeLetter();
        testMinCounts();
        testRequiredChars();
        testRequiredEachThree();
        testCombo();
        testFixedExact();
        testFixedRemainder();
        testFixedErrors();
        testFixedZeroAndRequired();
        testRequiredEntries();
        testMandatorySlots();
        testGenerateUnique();
        testLastCharType();
        testFirstLastDifferent();
        testMaxCharRepeat();
        testCustomCharSets();
        testPassphrase();
        testWordList();
        testConflictMessages();
        testInvalidConfigs();
        testEntropyAndStrength();
        testCloneAndConfigStability();
        testDistribution();
        testPerformance();
        long ms = (System.nanoTime() - start) / 1000000L;
        System.out.println();
        System.out.println("断言总数: " + checks + "，失败: " + failures + "，总耗时: " + ms + " ms");
        if (failures > 0) {
            System.out.println("结果: 失败");
            System.exit(1);
        }
        System.out.println("结果: 全部通过");
    }

    // ------------------------------------------------------------------
    // 测试用例
    // ------------------------------------------------------------------

    private static void testDefaults() {
        System.out.println("== 默认配置 ==");
        Config c = new Config();
        checkEq("VERSION", "1.2", PasswordCore.VERSION);
        checkEq("MIN_LENGTH", Integer.valueOf(2), Integer.valueOf(PasswordCore.MIN_LENGTH));
        checkEq("MAX_LENGTH", Integer.valueOf(100), Integer.valueOf(PasswordCore.MAX_LENGTH));
        checkEq("MAX_COUNT", Integer.valueOf(50), Integer.valueOf(PasswordCore.MAX_COUNT));
        checkEq("默认符号集 27 个", Integer.valueOf(27), Integer.valueOf(PasswordCore.DEFAULT_SYMBOLS.length()));
        checkEq("默认配置 validate", null, PasswordCore.validate(c));
        checkEq("默认池大小 89", Integer.valueOf(89), Integer.valueOf(PasswordCore.poolSize(c)));

        List<String> list = PasswordCore.generate(c);
        checkEq("默认 count=1", Integer.valueOf(1), Integer.valueOf(list.size()));
        String p = list.get(0);
        checkEq("默认长度 16", Integer.valueOf(16), Integer.valueOf(p.length()));
        ensureVisible("默认", p);
        check("默认无相邻重复", noAdjacent(p));

        Config c7 = new Config();
        c7.count = 7;
        c7.length = 12;
        List<String> seven = PasswordCore.generate(c7);
        checkEq("count=7 组数", Integer.valueOf(7), Integer.valueOf(seven.size()));
        boolean allLen = true;
        for (int i = 0; i < seven.size(); i++) {
            if (seven.get(i).length() != 12) {
                allLen = false;
            }
        }
        check("count=7 每组长度 12", allLen);

        Config c50 = new Config();
        c50.count = 50;
        c50.length = 4;
        checkEq("count=50 length=4 组数", Integer.valueOf(50), Integer.valueOf(PasswordCore.generate(c50).size()));
    }

    private static void testDigitsOnly() {
        System.out.println("== 只用数字 ==");
        Config c = new Config();
        c.useUpper = false;
        c.useLower = false;
        c.useDigits = true;
        c.useSymbols = false;
        c.length = 10;
        c.count = 20;
        checkEq("只用数字 validate", null, PasswordCore.validate(c));
        checkEq("只用数字池大小 10", Integer.valueOf(10), Integer.valueOf(PasswordCore.poolSize(c)));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            String p = list.get(i);
            if (p.length() != 10 || !allIn(p, "0123456789")) {
                ok = false;
            }
        }
        check("只用数字内容与长度", ok);
    }

    private static void testSymbolsOnly() {
        System.out.println("== 只用符号 ==");
        Config c = new Config();
        c.useUpper = false;
        c.useLower = false;
        c.useDigits = false;
        c.useSymbols = true;
        c.length = 16;
        c.count = 20;
        checkEq("只用符号 validate", null, PasswordCore.validate(c));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            if (!allIn(list.get(i), PasswordCore.DEFAULT_SYMBOLS)) {
                ok = false;
            }
        }
        check("只用符号只含默认符号集", ok);
    }

    private static void testCustomSymbols() {
        System.out.println("== 自定义符号集 ==");
        Config c = new Config();
        c.useUpper = false;
        c.useLower = false;
        c.useDigits = false;
        c.useSymbols = true;
        c.customSymbols = "!!!@@@";
        c.length = 8;
        c.count = 20;
        checkEq("自定义符号去重后池大小 2", Integer.valueOf(2), Integer.valueOf(PasswordCore.poolSize(c)));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            if (!allIn(list.get(i), "!@")) {
                ok = false;
            }
        }
        check("自定义符号替换默认符号集", ok);

        Config c2 = new Config();
        c2.useUpper = false;
        c2.useLower = false;
        c2.useDigits = false;
        c2.useSymbols = true;
        c2.customSymbols = "abc";
        checkEq("自定义符号池大小 3", Integer.valueOf(3), Integer.valueOf(PasswordCore.poolSize(c2)));
    }

    private static void testExtraChars() {
        System.out.println("== 额外字符 ==");
        Config c = new Config();
        c.useUpper = false;
        c.useLower = false;
        c.useDigits = true;
        c.useSymbols = false;
        c.extraChars = "xy";
        c.length = 16;
        c.count = 50;
        checkEq("额外字符池大小 12", Integer.valueOf(12), Integer.valueOf(PasswordCore.poolSize(c)));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        boolean sawX = false;
        boolean sawY = false;
        for (int i = 0; i < list.size(); i++) {
            String p = list.get(i);
            if (!allIn(p, "0123456789xy")) {
                ok = false;
            }
            if (p.indexOf('x') >= 0) {
                sawX = true;
            }
            if (p.indexOf('y') >= 0) {
                sawY = true;
            }
        }
        check("额外字符都出现在池内", ok);
        check("额外字符 x 会用到", sawX);
        check("额外字符 y 会用到", sawY);
    }

    private static void testExcludeAmbiguous() {
        System.out.println("== 排除易混淆 ==");
        Config c = new Config();
        c.excludeAmbiguous = true;
        c.length = 24;
        c.count = 50;
        checkEq("排除易混淆后池大小 69", Integer.valueOf(69), Integer.valueOf(PasswordCore.poolSize(c)));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            String p = list.get(i);
            for (int k = 0; k < p.length(); k++) {
                if (PasswordCore.AMBIGUOUS_CHARS.indexOf(p.charAt(k)) >= 0) {
                    ok = false;
                }
            }
        }
        check("输出不含任何易混淆字符", ok);

        Config d = new Config();
        check("默认池包含 0", PasswordCore.pool(d).contains(Character.valueOf('0')));
        check("默认池包含 O", PasswordCore.pool(d).contains(Character.valueOf('O')));
        check("默认池包含 1", PasswordCore.pool(d).contains(Character.valueOf('1')));
        check("默认池包含 l", PasswordCore.pool(d).contains(Character.valueOf('l')));
    }

    private static void testExcludeChars() {
        System.out.println("== 排除字符 ==");
        Config c = new Config();
        c.useUpper = false;
        c.useLower = false;
        c.useDigits = true;
        c.useSymbols = false;
        c.excludeChars = "0123";
        c.length = 8;
        c.count = 30;
        checkEq("排除字符后池大小 6", Integer.valueOf(6), Integer.valueOf(PasswordCore.poolSize(c)));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            if (!allIn(list.get(i), "456789")) {
                ok = false;
            }
        }
        check("输出不含被排除字符", ok);
    }

    private static void testNoAdjacentRepeat() {
        System.out.println("== 禁止相邻重复 ==");
        Config c = new Config();
        c.length = 32;
        boolean ok = true;
        long t0 = System.nanoTime();
        for (int i = 0; i < 1000; i++) {
            String p = PasswordCore.generateOne(c, RND);
            if (p.length() != 32 || !noAdjacent(p)) {
                ok = false;
            }
        }
        long ms = (System.nanoTime() - t0) / 1000000L;
        check("1000 组 × 长度 32 全部无相邻重复", ok);
        System.out.println("  1000 组 × 32 用时 " + ms + " ms");

        // 必须字符重复出现也必须分散
        Config r = new Config();
        r.useUpper = false;
        r.useLower = false;
        r.useDigits = true;
        r.useSymbols = false;
        r.requiredChars = "A";
        r.requiredEach = 2;
        r.length = 5;
        r.count = 30;
        List<String> list = PasswordCore.generate(r);
        boolean reqOk = true;
        for (int i = 0; i < list.size(); i++) {
            String p = list.get(i);
            if (countOf(p, 'A') < 2 || !noAdjacent(p)) {
                reqOk = false;
            }
        }
        check("必须字符重复 2 次仍无相邻相同", reqOk);
    }

    private static void testNoAnyRepeat() {
        System.out.println("== 整串不重复 ==");
        Config c = new Config();
        c.length = 20;
        c.count = 50;
        c.noAnyRepeat = true;
        checkEq("整串不重复 validate", null, PasswordCore.validate(c));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            String p = list.get(i);
            Set<Character> used = new HashSet<Character>();
            for (int k = 0; k < p.length(); k++) {
                if (!used.add(Character.valueOf(p.charAt(k)))) {
                    ok = false;
                }
            }
        }
        check("50 组长度 20 全部字符不重复", ok);
    }

    private static void testFirstMustBeLetter() {
        System.out.println("== 首位必须是字母 ==");
        Config c = new Config();
        c.useUpper = false;
        c.useLower = true;
        c.useDigits = true;
        c.useSymbols = false;
        c.firstMustBeLetter = true;
        c.length = 16;
        c.count = 50;
        checkEq("首位字母 validate", null, PasswordCore.validate(c));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            char ch = list.get(i).charAt(0);
            if (!(ch >= 'a' && ch <= 'z')) {
                ok = false;
            }
        }
        check("50 组首位都是小写字母", ok);

        Config bad = new Config();
        bad.useUpper = false;
        bad.useLower = false;
        bad.useDigits = true;
        bad.useSymbols = false;
        bad.firstMustBeLetter = true;
        checkContains("首位字母但池里没有字母", PasswordCore.validate(bad), "字母");
    }

    private static void testMinCounts() {
        System.out.println("== 各类最少数量 ==");
        Config c = new Config();
        c.length = 20;
        c.count = 30;
        c.minUpper = 2;
        c.minLower = 3;
        c.minDigits = 4;
        c.minSymbols = 1;
        checkEq("各类最少数量 validate", null, PasswordCore.validate(c));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            String p = list.get(i);
            if (countUpper(p) < 2 || countLower(p) < 3 || countDigits(p) < 4 || countSymbols(p) < 1) {
                ok = false;
            }
            if (!noAdjacent(p)) {
                ok = false;
            }
        }
        check("30 组均满足各类最少数量", ok);

        // 必须字符计入其所属类别的最少数量
        Config r = new Config();
        r.useUpper = false;
        r.useLower = false;
        r.useDigits = true;
        r.useSymbols = false;
        r.minDigits = 5;
        r.requiredChars = "5";
        r.length = 12;
        r.count = 30;
        checkEq("必须字符计入数字下限 validate", null, PasswordCore.validate(r));
        List<String> rl = PasswordCore.generate(r);
        boolean reqOk = true;
        for (int i = 0; i < rl.size(); i++) {
            String p = rl.get(i);
            if (countDigits(p) < 5 || p.indexOf('5') < 0) {
                reqOk = false;
            }
        }
        check("必须字符计入数字下限并进行生成", reqOk);
    }

    private static void testRequiredChars() {
        System.out.println("== 必须包含字符 ==");
        Config c = new Config();
        c.useUpper = false;
        c.useLower = false;
        c.useDigits = true;
        c.useSymbols = false;
        c.requiredChars = "x@";
        c.length = 10;
        c.count = 30;
        checkEq("必须字符强制入池后池大小 12", Integer.valueOf(12), Integer.valueOf(PasswordCore.poolSize(c)));
        checkEq("必须字符 validate", null, PasswordCore.validate(c));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            String p = list.get(i);
            if (p.indexOf('x') < 0 || p.indexOf('@') < 0 || p.length() != 10) {
                ok = false;
            }
        }
        check("30 组都包含 x 和 @", ok);

        // requiredChars 去重
        Config d = new Config();
        d.useUpper = false;
        d.useLower = false;
        d.useDigits = true;
        d.useSymbols = false;
        d.requiredChars = "@@@@";
        d.length = 8;
        d.count = 10;
        List<String> dl = PasswordCore.generate(d);
        boolean dupOk = true;
        for (int i = 0; i < dl.size(); i++) {
            if (countOf(dl.get(i), '@') < 1) {
                dupOk = false;
            }
        }
        check("重复书写的必须字符按去重处理", dupOk);
    }

    private static void testRequiredEachThree() {
        System.out.println("== 每个必须字符出现 3 次 ==");
        Config c = new Config();
        c.length = 20;
        c.count = 30;
        c.requiredChars = "aZ9";
        c.requiredEach = 3;
        checkEq("requiredEach=3 validate", null, PasswordCore.validate(c));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            String p = list.get(i);
            if (countOf(p, 'a') < 3 || countOf(p, 'Z') < 3 || countOf(p, '9') < 3) {
                ok = false;
            }
            if (!noAdjacent(p)) {
                ok = false;
            }
        }
        check("30 组必须字符都出现 >= 3 次且无相邻重复", ok);

        // requiredEach < 1 视为 1
        Config e = new Config();
        e.requiredChars = "Q";
        e.requiredEach = 0;
        e.length = 16;
        e.count = 10;
        List<String> el = PasswordCore.generate(e);
        boolean eOk = true;
        for (int i = 0; i < el.size(); i++) {
            if (el.get(i).indexOf('Q') < 0) {
                eOk = false;
            }
        }
        check("requiredEach=0 视为 1", eOk);
    }

    private static void testCombo() {
        System.out.println("== 组合配置 ==");
        Config c = new Config();
        c.length = 24;
        c.count = 5;
        c.minUpper = 2;
        c.minLower = 2;
        c.minDigits = 3;
        c.minSymbols = 2;
        c.excludeAmbiguous = true;
        c.requiredChars = "@#";
        c.requiredEach = 2;
        checkEq("组合配置 validate", null, PasswordCore.validate(c));
        List<String> list = PasswordCore.generate(c);
        boolean ok = true;
        for (int i = 0; i < list.size(); i++) {
            String p = list.get(i);
            if (countUpper(p) < 2 || countLower(p) < 2 || countDigits(p) < 3 || countSymbols(p) < 2) {
                ok = false;
            }
            if (countOf(p, '@') < 2 || countOf(p, '#') < 2) {
                ok = false;
            }
            if (!noAdjacent(p)) {
                ok = false;
            }
            for (int k = 0; k < p.length(); k++) {
                if (PasswordCore.AMBIGUOUS_CHARS.indexOf(p.charAt(k)) >= 0) {
                    ok = false;
                }
            }
        }
        check("组合配置 5 组全部满足所有约束", ok);
    }

    private static void testFixedExact() {
        System.out.println("== 固定数量（合计等于长度，应精确）==");
        Config c = new Config();
        c.length = 16;
        c.fixedUpper = 4;
        c.fixedLower = 6;
        c.fixedDigits = 4;
        c.fixedSymbols = 2;
        checkEq("固定数量合计=长度 validate", null, PasswordCore.validate(c));
        boolean ok = true;
        for (int i = 0; i < 200; i++) {
            String p = PasswordCore.generateOne(c, RND);
            if (p.length() != 16 || countUpper(p) != 4 || countLower(p) != 6
                    || countDigits(p) != 4 || countSymbols(p) != 2) {
                ok = false;
            }
        }
        check("200 组各类数量精确等于 4/6/4/2", ok);
    }

    private static void testFixedRemainder() {
        System.out.println("== 固定数量（有剩余随机位）==");
        Config c = new Config();
        c.length = 10;
        c.fixedUpper = 2;
        c.fixedLower = 2;
        c.fixedDigits = 2;
        c.fixedSymbols = 2;
        checkEq("固定数量合计<长度 validate", null, PasswordCore.validate(c));
        boolean ok = true;
        for (int i = 0; i < 100; i++) {
            String p = PasswordCore.generateOne(c, RND);
            if (p.length() != 10 || countUpper(p) < 2 || countLower(p) < 2
                    || countDigits(p) < 2 || countSymbols(p) < 2) {
                ok = false;
            }
        }
        check("100 组各类数量 >= 固定值且总长 10", ok);
    }

    private static void testFixedErrors() {
        System.out.println("== 固定数量错误配置 ==");
        Config a = new Config();
        a.length = 10;
        a.fixedUpper = 4;
        a.fixedLower = 4;
        a.fixedDigits = 4;
        checkContains("固定数量之和超长", PasswordCore.validate(a), "超过密码长度");

        Config b = new Config();
        b.fixedUpper = 2;
        b.useUpper = false;
        String errB = PasswordCore.validate(b);
        checkContains("固定大写但禁用大写", errB, "固定大写数量");
        checkContains("固定大写但禁用大写的未启用文案", errB, "未启用大写字母");

        Config c = new Config();
        c.fixedLower = 3;
        c.useLower = false;
        checkContains("固定小写但禁用小写", PasswordCore.validate(c), "未启用小写字母");

        Config d = new Config();
        d.fixedDigits = 2;
        d.useDigits = false;
        checkContains("固定数字但禁用数字", PasswordCore.validate(d), "未启用数字");

        Config e = new Config();
        e.fixedSymbols = 1;
        e.useSymbols = false;
        checkContains("固定符号但禁用符号", PasswordCore.validate(e), "未启用符号");

        Config f = new Config();
        f.length = 30;
        f.noAnyRepeat = true;
        f.fixedUpper = 30;
        checkContains("整串不重复下固定大写超过可用字符", PasswordCore.validate(f), "可用字符");

        Config g = new Config();
        g.fixedDigits = 2;
        g.excludeChars = "0123456789";
        checkContains("固定数字但数字池被排除空", PasswordCore.validate(g), "没有数字");

        Config h = new Config();
        h.fixedUpper = -2;
        checkContains("固定数量小于 -1", PasswordCore.validate(h), "不能小于 -1");
    }

    private static void testFixedZeroAndRequired() {
        System.out.println("== 固定数量 0 与必须字符叠加 ==");
        Config zero = new Config();
        zero.length = 12;
        zero.fixedUpper = 0;
        zero.fixedLower = 0;
        zero.fixedDigits = 0;
        zero.fixedSymbols = 0;
        checkEq("固定数量全 0 validate", null, PasswordCore.validate(zero));
        boolean zeroOk = true;
        for (int i = 0; i < 30; i++) {
            if (PasswordCore.generateOne(zero, RND).length() != 12) {
                zeroOk = false;
            }
        }
        check("固定数量全 0 等同不固定可生成", zeroOk);
        checkEq("固定数量全 0 时池大小 89", Integer.valueOf(89), Integer.valueOf(PasswordCore.poolSize(zero)));

        Config r = new Config();
        r.length = 12;
        r.requiredChars = "AB";
        r.fixedUpper = 5;
        checkEq("必须字符叠加固定大写 validate", null, PasswordCore.validate(r));
        boolean reqOk = true;
        for (int i = 0; i < 50; i++) {
            String p = PasswordCore.generateOne(r, RND);
            if (p.length() != 12 || countUpper(p) < 5 || p.indexOf('A') < 0 || p.indexOf('B') < 0) {
                reqOk = false;
            }
        }
        check("必须字符 AB + fixedUpper=5：大写>=5 且 A、B 都在", reqOk);
    }

    private static void testRequiredEntries() {
        System.out.println("== 每字符必含数量 requiredEntries ==");
        Config c = new Config();
        c.length = 16;
        c.fixedUpper = 1;
        c.fixedLower = 1;
        c.fixedDigits = 1;
        c.fixedSymbols = 1;
        c.requiredEntries = "A=2;b=1;!=1";
        checkEq("entries 混合配置 validate", null, PasswordCore.validate(c));
        boolean ok = true;
        for (int i = 0; i < 200; i++) {
            String p = PasswordCore.generateOne(c, RND);
            if (p.length() != 16 || countOf(p, 'A') < 2 || countOf(p, 'b') < 1
                    || countOf(p, '!') < 1) {
                ok = false;
            }
        }
        check("200 组 A>=2、b>=1、!>=1 且总长 16", ok);
        // entries 共 4 位；大写/小写/符号三类 fixed=1 已被覆盖，但数字类没有 entries
        // 可用，仍需补 1 位 → mandatorySlots = 4 + 1 = 5（不是 4）。
        checkEq("entries A2/b1/!1 + fixed 1/1/1/1 → mandatorySlots=5", Integer.valueOf(5),
                Integer.valueOf(PasswordCore.mandatorySlots(c)));

        Config c2 = new Config();
        c2.length = 16;
        c2.fixedUpper = 1;
        c2.fixedLower = 1;
        c2.fixedDigits = 1;
        c2.fixedSymbols = 1;
        c2.requiredEntries = "A=1;b=1;1=1;!=1";
        // 四类都被 entries 覆盖、entries 合计 4 → 4 + 0 = 4。
        checkEq("entries 覆盖四类时 mandatorySlots=4", Integer.valueOf(4),
                Integer.valueOf(PasswordCore.mandatorySlots(c2)));

        // 同一字符多次出现：合并求和
        Config d = new Config();
        d.length = 8;
        d.requiredEntries = "A=2;A=1";
        checkEq("重复条目合并 validate", null, PasswordCore.validate(d));
        boolean dupOk = true;
        for (int i = 0; i < 30; i++) {
            if (countOf(PasswordCore.generateOne(d, RND), 'A') < 3) {
                dupOk = false;
            }
        }
        check("重复条目 A=2;A=1 → A 至少出现 3 次", dupOk);

        // 格式错误
        checkContains("格式错误：缺少等号", entriesError("A2"), "格式不正确");
        checkContains("格式错误：次数为空", entriesError("A="), "格式不正确");
        checkContains("格式错误：缺少字符", entriesError("=2"), "格式不正确");

        // 与排除规则冲突
        Config e = new Config();
        e.requiredEntries = "A=1";
        e.excludeChars = "A";
        checkContains("entries 与排除规则冲突", PasswordCore.validate(e), "与排除规则冲突");

        // 与整串不重复冲突
        Config f = new Config();
        f.length = 16;
        f.noAnyRepeat = true;
        f.requiredEntries = "A=2";
        checkContains("整串不重复与 entries 次数冲突", PasswordCore.validate(f), "不重复");

        // 与禁止相邻重复冲突：length 6 时同一字符最多 3 次
        Config g = new Config();
        g.length = 6;
        g.requiredEntries = "A=4";
        checkContains("相邻重复与 entries 次数冲突", PasswordCore.validate(g), "相邻");

        // 总位数超过长度
        Config h = new Config();
        h.length = 16;
        h.noAdjacentRepeat = false;
        h.requiredEntries = "A=20";
        checkContains("entries 总位数超过长度", PasswordCore.validate(h), "超过密码长度");

        // entries 字符强制入池（即使不属于任何启用类别）
        Config k = new Config();
        k.useUpper = false;
        k.useLower = false;
        k.useDigits = true;
        k.useSymbols = false;
        k.length = 8;
        k.requiredEntries = "x=1";
        checkEq("entries 强制入池 validate", null, PasswordCore.validate(k));
        check("entries 字符 x 进入池", PasswordCore.pool(k).contains(Character.valueOf('x')));
        boolean kOk = true;
        for (int i = 0; i < 30; i++) {
            if (PasswordCore.generateOne(k, RND).indexOf('x') < 0) {
                kOk = false;
            }
        }
        check("entries 字符 x 每次都会出现", kOk);

        // 与 requiredChars × requiredEach 叠加
        Config m = new Config();
        m.length = 16;
        m.requiredChars = "B";
        m.requiredEach = 2;
        m.requiredEntries = "A=2";
        checkEq("requiredChars 与 entries 叠加 validate", null, PasswordCore.validate(m));
        boolean mixOk = true;
        for (int i = 0; i < 50; i++) {
            String p = PasswordCore.generateOne(m, RND);
            if (p.length() != 16 || countOf(p, 'A') < 2 || countOf(p, 'B') < 2) {
                mixOk = false;
            }
        }
        check("requiredChars B×2 + entries A=2 同时满足", mixOk);
    }

    private static String entriesError(String value) {
        Config c = new Config();
        c.requiredEntries = value;
        return PasswordCore.validate(c);
    }

    private static void testMandatorySlots() {
        System.out.println("== 固定占用位数 mandatorySlots ==");
        Config a = new Config();
        a.length = 16;
        a.fixedUpper = 1;
        a.fixedLower = 1;
        a.fixedDigits = 1;
        a.fixedSymbols = 1;
        checkEq("无必含时 fixed 1/1/1/1 → mandatorySlots=4", Integer.valueOf(4),
                Integer.valueOf(PasswordCore.mandatorySlots(a)));

        Config b = new Config();
        b.length = 16;
        b.fixedUpper = 1;
        b.fixedLower = 1;
        b.fixedDigits = 1;
        b.fixedSymbols = 1;
        b.requiredChars = "Ab1!";
        b.requiredEach = 2;
        // 必含 4 字 × 2 = 8 位；'A' 大写、'b' 小写、'1' 数字、'!' 符号，
        // 四类各已有 2 个 >= fixed 1，无需再补 → 8 位（剩余随机位 = 16 - 8 = 8）。
        checkEq("必含 Ab1! ×2 已覆盖四类 fixed=1 → mandatorySlots=8", Integer.valueOf(8),
                Integer.valueOf(PasswordCore.mandatorySlots(b)));

        Config c = new Config();
        c.length = 16;
        c.fixedUpper = 2;
        c.fixedLower = 2;
        c.fixedDigits = 2;
        c.fixedSymbols = 2;
        checkEq("无必含时 fixed 2/2/2/2 → mandatorySlots=8", Integer.valueOf(8),
                Integer.valueOf(PasswordCore.mandatorySlots(c)));
    }

    private static void testGenerateUnique() {
        System.out.println("== 互不相同生成 generateUnique ==");

        // 只用数字、2 位、请求 50 组（空间足够：noAdjacentRepeat 下 10×9=90 种）
        Config digits = new Config();
        digits.useUpper = false;
        digits.useLower = false;
        digits.useDigits = true;
        digits.useSymbols = false;
        digits.length = 2;
        digits.count = 50;
        List<String> digitList = PasswordCore.generateUnique(digits);
        checkEq("只用数字 2 位请求 50 组返回 50 组", Integer.valueOf(50),
                Integer.valueOf(digitList.size()));
        checkEq("只用数字 2 位 50 组互不相同", Integer.valueOf(50),
                Integer.valueOf(uniqueCount(digitList)));

        // 组合空间耗尽：只剩 0/1 的 2 位数字（noAdjacentRepeat 默认开 → 只有 01、10 两种）
        Config small = new Config();
        small.useUpper = false;
        small.useLower = false;
        small.useDigits = true;
        small.useSymbols = false;
        small.excludeChars = "23456789";
        small.length = 2;
        small.count = 50;
        checkEq("空间不足配置 validate", null, PasswordCore.validate(small));
        List<String> smallList = PasswordCore.generateUnique(small);
        check("空间不足时返回数量不超过可用组合（<=10）", smallList.size() <= 10);
        check("空间不足时没有重复密码", uniqueCount(smallList) == smallList.size());
        boolean smallOk = true;
        for (int i = 0; i < smallList.size(); i++) {
            String p = smallList.get(i);
            if (p.length() != 2 || !allIn(p, "01") || p.charAt(0) == p.charAt(1)) {
                smallOk = false;
            }
        }
        check("空间不足时每条都是合法的两位 0/1 密码", smallOk);
        checkEq("generate 行为不变：仍返回 count 组（可重复）", Integer.valueOf(50),
                Integer.valueOf(PasswordCore.generate(small).size()));

        // 空间充足：默认配置
        Config big = new Config();
        big.length = 16;
        big.count = 50;
        List<String> bigList = PasswordCore.generateUnique(big);
        checkEq("默认配置请求 50 组返回 50 组", Integer.valueOf(50),
                Integer.valueOf(bigList.size()));
        checkEq("默认配置 50 组互不相同", Integer.valueOf(50),
                Integer.valueOf(uniqueCount(bigList)));

        // 固定配比：每组数量精确且互不相同
        Config fixed = new Config();
        fixed.length = 16;
        fixed.count = 20;
        fixed.fixedUpper = 4;
        fixed.fixedLower = 6;
        fixed.fixedDigits = 4;
        fixed.fixedSymbols = 2;
        List<String> fixedList = PasswordCore.generateUnique(fixed);
        checkEq("fixed 配比请求 20 组返回 20 组", Integer.valueOf(20),
                Integer.valueOf(fixedList.size()));
        checkEq("fixed 配比 20 组互不相同", Integer.valueOf(20),
                Integer.valueOf(uniqueCount(fixedList)));
        boolean fixedOk = true;
        for (int i = 0; i < fixedList.size(); i++) {
            String p = fixedList.get(i);
            if (p.length() != 16 || countUpper(p) != 4 || countLower(p) != 6
                    || countDigits(p) != 4 || countSymbols(p) != 2) {
                fixedOk = false;
            }
        }
        check("fixed 配比每组数量精确", fixedOk);

        // 每字符必含数量
        Config entries = new Config();
        entries.length = 12;
        entries.count = 20;
        entries.requiredEntries = "A=2;b=1";
        List<String> entryList = PasswordCore.generateUnique(entries);
        checkEq("entries 配置请求 20 组返回 20 组", Integer.valueOf(20),
                Integer.valueOf(entryList.size()));
        checkEq("entries 配置 20 组互不相同", Integer.valueOf(20),
                Integer.valueOf(uniqueCount(entryList)));

        // 非法配置仍然抛 IllegalArgumentException
        Config bad = new Config();
        bad.length = 1;
        try {
            PasswordCore.generateUnique(bad);
            check("非法配置 generateUnique 应抛异常", false);
        } catch (IllegalArgumentException e) {
            check("非法配置 generateUnique 抛 IllegalArgumentException", true);
        }
    }

    private static int uniqueCount(List<String> list) {
        Set<String> set = new HashSet<String>();
        for (int i = 0; i < list.size(); i++) {
            set.add(list.get(i));
        }
        return set.size();
    }

    private static void testLastCharType() {
        System.out.println("== 末位字符类型 lastCharType ==");
        Config invalid = new Config();
        invalid.lastCharType = 3;
        checkContains("lastCharType 非法值", PasswordCore.validate(invalid), "末位");

        Config letters = new Config();
        letters.useDigits = false;
        letters.useSymbols = false;
        letters.lastCharType = 0;
        checkEq("末位字母 validate", null, PasswordCore.validate(letters));
        boolean letterOk = true;
        for (int i = 0; i < 300; i++) {
            String p = PasswordCore.generateOne(letters, RND);
            if (!isAsciiLetter(p.charAt(p.length() - 1))) {
                letterOk = false;
            }
        }
        check("300 组末位都是字母", letterOk);

        Config digits = new Config();
        digits.lastCharType = 1;
        boolean digitOk = true;
        for (int i = 0; i < 300; i++) {
            String p = PasswordCore.generateOne(digits, RND);
            if (!isDigit(p.charAt(p.length() - 1))) {
                digitOk = false;
            }
        }
        check("300 组末位都是数字", digitOk);

        Config symbols = new Config();
        symbols.useUpper = false;
        symbols.useLower = false;
        symbols.useDigits = false;
        symbols.useSymbols = true;
        symbols.lastCharType = 2;
        boolean symbolOk = true;
        for (int i = 0; i < 300; i++) {
            char ch = PasswordCore.generateOne(symbols, RND).charAt(symbols.length - 1);
            if (isAsciiLetter(ch) || isDigit(ch)) {
                symbolOk = false;
            }
        }
        check("300 组末位都是符号", symbolOk);

        Config noLetter = new Config();
        noLetter.useUpper = false;
        noLetter.useLower = false;
        noLetter.useDigits = true;
        noLetter.useSymbols = false;
        noLetter.lastCharType = 0;
        checkContains("末位字母但池里没有字母", PasswordCore.validate(noLetter), "字母");

        Config noDigit = new Config();
        noDigit.useDigits = false;
        noDigit.lastCharType = 1;
        checkContains("末位数字但池里没有数字", PasswordCore.validate(noDigit), "数字");

        Config noSymbol = new Config();
        noSymbol.useSymbols = false;
        noSymbol.lastCharType = 2;
        checkContains("末位符号但池里没有符号", PasswordCore.validate(noSymbol), "符号");

        Config unlimited = new Config();
        checkEq("lastCharType=-1 不限", null, PasswordCore.validate(unlimited));
    }

    private static void testFirstLastDifferent() {
        System.out.println("== 首尾不同 firstLastDifferent ==");
        Config c = new Config();
        c.firstLastDifferent = true;
        checkEq("首尾不同 validate", null, PasswordCore.validate(c));
        boolean ok = true;
        for (int i = 0; i < 300; i++) {
            String p = PasswordCore.generateOne(c, RND);
            if (p.charAt(0) == p.charAt(p.length() - 1)) {
                ok = false;
            }
        }
        check("300 组首尾不同", ok);

        Config both = new Config();
        both.firstLastDifferent = true;
        both.lastCharType = 1;
        boolean bothOk = true;
        for (int i = 0; i < 100; i++) {
            String p = PasswordCore.generateOne(both, RND);
            if (p.charAt(0) == p.charAt(p.length() - 1)
                    || !isDigit(p.charAt(p.length() - 1))) {
                bothOk = false;
            }
        }
        check("首尾不同 + 末位数字组合", bothOk);

        Config one = new Config();
        one.firstLastDifferent = true;
        one.length = 1;
        checkContains("首尾不同但长度为 1", PasswordCore.validate(one), "首尾");
    }

    private static void testMaxCharRepeat() {
        System.out.println("== 每字符最多重复 maxCharRepeat ==");
        Config c = new Config();
        c.maxCharRepeat = 2;
        checkEq("maxCharRepeat=2 validate", null, PasswordCore.validate(c));
        boolean ok = true;
        for (int i = 0; i < 300; i++) {
            if (!maxRepeatAtMost(PasswordCore.generateOne(c, RND), 2)) {
                ok = false;
            }
        }
        check("300 组每个字符最多出现 2 次", ok);

        Config exactly = new Config();
        exactly.maxCharRepeat = 1;
        checkEq("maxCharRepeat=1 validate", null, PasswordCore.validate(exactly));
        boolean exactlyOk = true;
        for (int i = 0; i < 100; i++) {
            if (!maxRepeatAtMost(PasswordCore.generateOne(exactly, RND), 1)) {
                exactlyOk = false;
            }
        }
        check("100 组每个字符最多出现 1 次", exactlyOk);

        Config fixed = new Config();
        fixed.maxCharRepeat = 2;
        fixed.fixedDigits = 5;
        checkContains("fixedDigits=5 超过 maxCharRepeat=2", PasswordCore.validate(fixed), "最多重复");

        Config negative = new Config();
        negative.maxCharRepeat = -1;
        checkContains("maxCharRepeat 为负数", PasswordCore.validate(negative), "负数");
    }

    private static void testCustomCharSets() {
        System.out.println("== 自定义每类字符集 ==");
        Config upper = new Config();
        upper.useUpper = true;
        upper.useLower = false;
        upper.useDigits = false;
        upper.useSymbols = false;
        upper.customUpperChars = "ABC";
        upper.length = 8;
        checkEq("customUpperChars=ABC 池大小 3", Integer.valueOf(3),
                Integer.valueOf(PasswordCore.poolSize(upper)));
        boolean upperOk = true;
        for (int i = 0; i < 100; i++) {
            if (!allIn(PasswordCore.generateOne(upper, RND), "ABC")) {
                upperOk = false;
            }
        }
        check("100 组只含 A/B/C", upperOk);

        Config lower = new Config();
        lower.useUpper = false;
        lower.useLower = true;
        lower.useDigits = false;
        lower.useSymbols = false;
        lower.customLowerChars = "xyz";
        lower.length = 8;
        checkEq("customLowerChars=xyz 池大小 3", Integer.valueOf(3),
                Integer.valueOf(PasswordCore.poolSize(lower)));
        boolean lowerOk = true;
        for (int i = 0; i < 100; i++) {
            if (!allIn(PasswordCore.generateOne(lower, RND), "xyz")) {
                lowerOk = false;
            }
        }
        check("100 组只含 x/y/z", lowerOk);

        Config digits = new Config();
        digits.useUpper = false;
        digits.useLower = false;
        digits.useDigits = true;
        digits.useSymbols = false;
        digits.customDigitChars = "123";
        digits.length = 8;
        checkEq("customDigitChars=123 池大小 3", Integer.valueOf(3),
                Integer.valueOf(PasswordCore.poolSize(digits)));
        boolean digitOk = true;
        for (int i = 0; i < 100; i++) {
            if (!allIn(PasswordCore.generateOne(digits, RND), "123")) {
                digitOk = false;
            }
        }
        check("100 组只含 1/2/3", digitOk);
    }

    private static void testPassphrase() {
        System.out.println("== 密码短语模式 ==");
        Config c = new Config();
        c.passphrase = true;
        c.phraseWords = 4;
        c.phraseSeparator = "-";
        c.phraseCapitalize = true;
        c.phraseAddNumber = true;
        c.count = 50;
        checkEq("短语默认配置 validate", null, PasswordCore.validate(c));
        List<String> list = PasswordCore.generate(c);
        checkEq("短语 count=50 组数", Integer.valueOf(50), Integer.valueOf(list.size()));
        boolean formatOk = true;
        for (int i = 0; i < list.size(); i++) {
            String[] parts = list.get(i).split("-", -1);
            if (parts.length != 4) {
                formatOk = false;
                continue;
            }
            for (int k = 0; k < 3; k++) {
                if (!parts[k].matches("[A-Z][a-z]{2,7}")) {
                    formatOk = false;
                }
            }
            if (!parts[3].matches("[A-Z][a-z]{2,7}[0-9]")) {
                formatOk = false;
            }
        }
        check("50 组都是 4 段、每段首字母大写、末尾为数字", formatOk);
        checkEq("50 组短语互不相同", Integer.valueOf(50), Integer.valueOf(uniqueCount(list)));

        // 短语模式跳过长度 / 固定数量 / 必须字符等规则
        Config lenient = new Config();
        lenient.passphrase = true;
        lenient.phraseWords = 2;
        lenient.phraseSeparator = ".";
        lenient.phraseCapitalize = false;
        lenient.phraseAddNumber = false;
        lenient.length = 1;
        lenient.fixedUpper = 5;
        lenient.requiredChars = "@@";
        checkEq("短语模式跳过长度/固定数量/必须字符校验", null, PasswordCore.validate(lenient));
        boolean lowerOk = true;
        for (int i = 0; i < 20; i++) {
            if (!PasswordCore.generateOne(lenient, RND).matches("[a-z]{3,8}\\.[a-z]{3,8}")) {
                lowerOk = false;
            }
        }
        check("分隔符 . 且不大写时格式正确", lowerOk);

        Config unique = new Config();
        unique.passphrase = true;
        unique.phraseWords = 3;
        unique.phraseSeparator = " ";
        unique.count = 30;
        List<String> uniqueList = PasswordCore.generateUnique(unique);
        checkEq("generateUnique 短语返回 30 组", Integer.valueOf(30), Integer.valueOf(uniqueList.size()));
        checkEq("generateUnique 短语 30 组互不相同", Integer.valueOf(30),
                Integer.valueOf(uniqueCount(uniqueList)));

        Config tooMany = new Config();
        tooMany.passphrase = true;
        tooMany.phraseWords = 11;
        checkContains("phraseWords=11 非法", PasswordCore.validate(tooMany), "词数");

        Config badSep = new Config();
        badSep.passphrase = true;
        badSep.phraseSeparator = "|";
        checkContains("分隔符 | 非法", PasswordCore.validate(badSep), "分隔符");

        Config longSep = new Config();
        longSep.passphrase = true;
        longSep.phraseSeparator = "abcdef";
        checkContains("分隔符 abcdef 非法", PasswordCore.validate(longSep), "分隔符");

        Config entropyCfg = new Config();
        entropyCfg.passphrase = true;
        entropyCfg.phraseWords = 4;
        entropyCfg.phraseAddNumber = false;
        double expected = Math.round(4 * log2(PasswordCore.wordListSize()) * 10.0) / 10.0;
        check("短语熵（4 词）与手算一致",
                Math.abs(PasswordCore.entropyBits(entropyCfg) - expected) < 0.051);

        entropyCfg.phraseAddNumber = true;
        double expectedWithNumber =
                Math.round((4 * log2(PasswordCore.wordListSize()) + 3.32) * 10.0) / 10.0;
        check("短语熵（4 词 + 数字）与手算一致",
                Math.abs(PasswordCore.entropyBits(entropyCfg) - expectedWithNumber) < 0.051);
    }

    private static void testWordList() {
        System.out.println("== 单词表 ==");
        check("wordListSize() >= 500", PasswordCore.wordListSize() >= 500);
        String[] words = wordListWords();
        check("单词表 WORDS 可读取", words != null);
        if (words == null) {
            return;
        }
        boolean formatOk = true;
        boolean uniqueOk = true;
        Set<String> distinct = new HashSet<String>();
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            if (word == null || word.length() < 3 || word.length() > 8 || !allLower(word)) {
                formatOk = false;
            }
            if (!distinct.add(word)) {
                uniqueOk = false;
            }
        }
        check("单词表全部为 3-8 位小写字母", formatOk);
        check("单词表没有重复单词", uniqueOk);
        checkEq("单词表词数等于 wordListSize()", Integer.valueOf(words.length),
                Integer.valueOf(PasswordCore.wordListSize()));
    }

    /** 通过反射读取 WordList.WORDS（该类为包内可见，测试在默认包）。 */
    private static String[] wordListWords() {
        try {
            Class<?> cls = Class.forName("io.dsh.passgen.WordList");
            java.lang.reflect.Field field = cls.getDeclaredField("WORDS");
            field.setAccessible(true);
            return (String[]) field.get(null);
        } catch (Exception e) {
            System.out.println("  读取 WordList.WORDS 失败: " + e);
            return null;
        }
    }

    private static boolean isAsciiLetter(char ch) {
        return (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z');
    }

    private static boolean isDigit(char ch) {
        return ch >= '0' && ch <= '9';
    }

    private static boolean allLower(String s) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch < 'a' || ch > 'z') {
                return false;
            }
        }
        return true;
    }

    private static boolean maxRepeatAtMost(String s, int limit) {
        for (int i = 0; i < s.length(); i++) {
            if (countOf(s, s.charAt(i)) > limit) {
                return false;
            }
        }
        return true;
    }

    private static double log2(double v) {
        return Math.log(v) / Math.log(2.0);
    }

    private static void testConflictMessages() {
        System.out.println("== 冲突与错误文案 ==");
        Config c = new Config();
        c.requiredChars = "0";
        c.excludeAmbiguous = true;
        checkEq("必须字符与易混淆冲突的文案", "必须包含的字符「0」与排除规则冲突",
                PasswordCore.validate(c));
        expectIllegalArgument("冲突配置 generate 抛 IllegalArgumentException", c);

        Config d = new Config();
        d.requiredChars = "x";
        d.excludeChars = "x";
        checkContains("必须字符与 excludeChars 冲突", PasswordCore.validate(d), "与排除规则冲突");

        Config e = new Config();
        e.length = 4;
        e.requiredChars = "A";
        e.requiredEach = 3;
        checkContains("相邻重复与 requiredEach 冲突", PasswordCore.validate(e), "相邻");

        Config f = new Config();
        f.length = 20;
        f.noAnyRepeat = true;
        f.requiredChars = "ab";
        f.requiredEach = 2;
        checkContains("整串不重复与 requiredEach 冲突", PasswordCore.validate(f), "不重复");
    }

    private static void testInvalidConfigs() {
        System.out.println("== 极端 / 非法配置 ==");
        Config a = new Config();
        a.length = 1;
        checkContains("长度过小", PasswordCore.validate(a), "密码长度需在 2 到 100 之间");
        expectIllegalArgument("长度过小时 generate 抛异常", a);

        Config b = new Config();
        b.length = 101;
        checkContains("长度过大", PasswordCore.validate(b), "长度");

        Config c = new Config();
        c.count = 0;
        checkContains("数量过小", PasswordCore.validate(c), "数量");

        Config d = new Config();
        d.count = 51;
        checkContains("数量过大", PasswordCore.validate(d), "数量");

        Config e = new Config();
        e.useUpper = false;
        e.useLower = false;
        e.useDigits = false;
        e.useSymbols = false;
        checkContains("没有任何字符来源", PasswordCore.validate(e), "至少");

        Config f = new Config();
        f.length = 100;
        f.minUpper = 60;
        f.minLower = 50;
        checkContains("各类最少次数之和超长", PasswordCore.validate(f), "超过密码长度");

        Config g = new Config();
        g.length = 30;
        g.requiredChars = "ABCDEFGHIJKLMNOPQRST";
        g.requiredEach = 2;
        checkContains("必须字符总位数超长", PasswordCore.validate(g), "超过密码长度");

        Config h = new Config();
        h.useUpper = false;
        h.useLower = false;
        h.useDigits = true;
        h.useSymbols = false;
        h.noAnyRepeat = true;
        h.length = 20;
        checkContains("整串不重复但长度超池", PasswordCore.validate(h), "不重复");
        expectIllegalArgument("整串不重复无解 generate 抛异常", h);

        Config i = new Config();
        i.useUpper = false;
        i.useLower = false;
        i.useDigits = false;
        i.useSymbols = false;
        i.extraChars = "x";
        i.length = 8;
        checkContains("池只有 1 个字符又要禁止相邻重复", PasswordCore.validate(i), "至少需要 2 个可用字符");
        expectIllegalArgument("池只有 1 个字符 generate 抛异常", i);

        Config j = new Config();
        j.length = 4;
        j.minSymbols = 4;
        j.firstMustBeLetter = true;
        checkContains("约束占满长度导致首位无法为字母", PasswordCore.validate(j), "首位必须是字母");
        expectIllegalArgument("首位无来源 generate 抛异常", j);

        Config k = new Config();
        k.length = 20;
        k.minUpper = 3;
        k.useUpper = false;
        checkContains("禁用大写却要求大写最少次数", PasswordCore.validate(k), "未启用大写字母");
    }

    private static void testEntropyAndStrength() {
        System.out.println("== 熵与强度 ==");
        Config c = new Config();
        checkEq("默认池大小 89", Integer.valueOf(89), Integer.valueOf(PasswordCore.poolSize(c)));
        double e = PasswordCore.entropyBits(c);
        check("默认熵约 103.6 位", Math.abs(e - 103.6) < 0.051);
        checkEq("默认强度 强", "强", PasswordCore.strengthLabel(e));

        Config d = new Config();
        d.useUpper = false;
        d.useLower = false;
        d.useDigits = true;
        d.useSymbols = false;
        d.length = 10;
        double e10 = PasswordCore.entropyBits(d);
        check("10 位纯数字熵约 33.2 位", Math.abs(e10 - 33.2) < 0.051);
        checkEq("10 位纯数字强度 弱", "弱", PasswordCore.strengthLabel(e10));

        Config r = new Config();
        r.length = 10;
        r.noAnyRepeat = true;
        double expected = 0.0;
        for (int i = 0; i < 10; i++) {
            expected += Math.log(89.0 - i) / Math.log(2.0);
        }
        expected = Math.round(expected * 10.0) / 10.0;
        check("整串不重复熵按 Σlog2(pool-i)", Math.abs(PasswordCore.entropyBits(r) - expected) < 0.051);

        Config zero = new Config();
        zero.useUpper = false;
        zero.useLower = false;
        zero.useDigits = false;
        zero.useSymbols = false;
        zero.extraChars = "x";
        zero.noAdjacentRepeat = false;
        zero.length = 8;
        check("池只有 1 个字符时熵为 0", PasswordCore.entropyBits(zero) == 0.0);

        checkEq("强度 27.9", "很弱", PasswordCore.strengthLabel(27.9));
        checkEq("强度 28.0", "弱", PasswordCore.strengthLabel(28.0));
        checkEq("强度 35.9", "弱", PasswordCore.strengthLabel(35.9));
        checkEq("强度 36.0", "中等", PasswordCore.strengthLabel(36.0));
        checkEq("强度 59.9", "中等", PasswordCore.strengthLabel(59.9));
        checkEq("强度 60.0", "强", PasswordCore.strengthLabel(60.0));
        checkEq("强度 127.9", "强", PasswordCore.strengthLabel(127.9));
        checkEq("强度 128.0", "很强", PasswordCore.strengthLabel(128.0));
    }

    private static void testCloneAndConfigStability() {
        System.out.println("== clone 与配置稳定性 ==");
        Config c = new Config();
        c.length = 20;
        Config copy = c.clone();
        c.length = 12;
        checkEq("clone 后改原对象不影响副本", Integer.valueOf(20), Integer.valueOf(copy.length));

        Config d = new Config();
        d.length = 18;
        d.count = 5;
        d.minDigits = 2;
        d.requiredChars = "Q";
        String before = snapshot(d);
        PasswordCore.generate(d);
        PasswordCore.generate(d);
        checkEq("多次生成不修改 Config", before, snapshot(d));

        List<String> first = PasswordCore.generate(d);
        List<String> second = PasswordCore.generate(d);
        boolean anyDiff = false;
        for (int i = 0; i < first.size(); i++) {
            if (!first.get(i).equals(second.get(i))) {
                anyDiff = true;
            }
        }
        check("重复调用结果彼此独立", anyDiff);
    }

    private static void testDistribution() {
        System.out.println("== 10000 组分布统计 ==");
        Config c = new Config();
        c.length = 16;
        int samples = 10000;
        int upper = 0;
        int lower = 0;
        int digit = 0;
        int symbol = 0;
        Set<Character> seen = new HashSet<Character>();
        for (int i = 0; i < samples; i++) {
            String p = PasswordCore.generateOne(c, RND);
            for (int k = 0; k < p.length(); k++) {
                char ch = p.charAt(k);
                seen.add(Character.valueOf(ch));
                if (ch >= 'A' && ch <= 'Z') {
                    upper++;
                } else if (ch >= 'a' && ch <= 'z') {
                    lower++;
                } else if (ch >= '0' && ch <= '9') {
                    digit++;
                } else {
                    symbol++;
                }
            }
        }
        double total = (double) samples * c.length;
        checkRatio("大写字母比例", upper / total, 26.0 / 89.0);
        checkRatio("小写字母比例", lower / total, 26.0 / 89.0);
        checkRatio("数字比例", digit / total, 10.0 / 89.0);
        checkRatio("符号比例", symbol / total, 27.0 / 89.0);

        List<Character> pool = PasswordCore.pool(c);
        int missing = 0;
        for (int i = 0; i < pool.size(); i++) {
            if (!seen.contains(pool.get(i))) {
                missing++;
            }
        }
        checkEq("10000 组覆盖池内全部 89 个字符", Integer.valueOf(0), Integer.valueOf(missing));
    }

    private static void testPerformance() {
        System.out.println("== 性能 ==");
        Config c = new Config();
        c.length = 32;
        long t0 = System.nanoTime();
        for (int i = 0; i < 1000; i++) {
            PasswordCore.generateOne(c, RND);
        }
        long ms = (System.nanoTime() - t0) / 1000000L;
        check("1000 组 × 长度 32 耗时 " + ms + " ms（< 10000 ms）", ms < 10000);
    }

    // ------------------------------------------------------------------
    // 断言与工具
    // ------------------------------------------------------------------

    private static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    private static void checkEq(String name, Object expected, Object actual) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name + "（期望=" + expected + "，实际=" + actual + "）");
        }
    }

    private static void checkContains(String name, String actual, String expectedPart) {
        boolean ok = actual != null && actual.indexOf(expectedPart) >= 0;
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name + "（期望包含「" + expectedPart + "」，实际=" + actual + "）");
        }
    }

    private static void checkRatio(String name, double actual, double expected) {
        boolean ok = actual > expected * 0.6 && actual < expected * 1.4;
        String msg = name + "=" + String.format(Locale.ROOT, "%.4f", actual)
                + "（期望≈" + String.format(Locale.ROOT, "%.4f", expected) + "）";
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + msg);
        }
    }

    private static void expectIllegalArgument(String name, Config c) {
        try {
            PasswordCore.generate(c);
            check(name + "（没有抛异常）", false);
        } catch (IllegalArgumentException e) {
            check(name, true);
        } catch (RuntimeException e) {
            check(name + "（异常类型=" + e.getClass().getName() + "）", false);
        }
    }

    private static void ensureVisible(String name, String s) {
        boolean ok = true;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch <= 32 || ch > 126) {
                ok = false;
            }
        }
        check(name + " 字符均可显示", ok);
    }

    private static boolean allIn(String s, String allowed) {
        for (int i = 0; i < s.length(); i++) {
            if (allowed.indexOf(s.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }

    private static boolean noAdjacent(String s) {
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) == s.charAt(i - 1)) {
                return false;
            }
        }
        return true;
    }

    private static int countOf(String s, char ch) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == ch) {
                n++;
            }
        }
        return n;
    }

    private static int countUpper(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= 'A' && ch <= 'Z') {
                n++;
            }
        }
        return n;
    }

    private static int countLower(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= 'a' && ch <= 'z') {
                n++;
            }
        }
        return n;
    }

    private static int countDigits(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= '0' && ch <= '9') {
                n++;
            }
        }
        return n;
    }

    private static int countSymbols(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            boolean alnum = (ch >= '0' && ch <= '9') || (ch >= 'A' && ch <= 'Z')
                    || (ch >= 'a' && ch <= 'z');
            if (!alnum) {
                n++;
            }
        }
        return n;
    }

    private static String snapshot(Config c) {
        return c.length + "|" + c.count + "|" + c.useUpper + "|" + c.useLower + "|" + c.useDigits
                + "|" + c.useSymbols + "|" + c.customSymbols + "|" + c.extraChars + "|"
                + c.excludeChars + "|" + c.excludeAmbiguous + "|" + c.noAdjacentRepeat + "|"
                + c.noAnyRepeat + "|" + c.firstMustBeLetter + "|" + c.minUpper + "|" + c.minLower
                + "|" + c.minDigits + "|" + c.minSymbols + "|" + c.requiredChars + "|" + c.requiredEach
                + "|" + c.lastCharType + "|" + c.firstLastDifferent + "|" + c.maxCharRepeat
                + "|" + c.customUpperChars + "|" + c.customLowerChars + "|" + c.customDigitChars
                + "|" + c.passphrase + "|" + c.phraseWords + "|" + c.phraseSeparator
                + "|" + c.phraseCapitalize + "|" + c.phraseAddNumber;
    }
}
