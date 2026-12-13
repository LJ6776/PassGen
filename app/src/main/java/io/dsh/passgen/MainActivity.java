package io.dsh.passgen;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 随机密码生成器 v2 —— 极简双主题界面。
 *
 * <p>纯 Android Framework 实现：亮/暗主题切换、悬浮生成按钮、每类字符数量可直接编辑、
 * 长度/组数滑杆 + 数字直接输入、生成后自动回到结果。</p>
 */
public class MainActivity extends Activity {

    private static final String PREFS = "passgen";
    private static final String APP_VERSION = "5.5";

    /** 版本更新记录（最新在前）。 */
    private static final String[][] CHANGELOG = {
            {"5.5", "关于页新增版本号与每个版本的更新记录"},
            {"5.4", "修复关闭类型/预设开关/必含字符等 bug；新增吉祥/谐音数字模式"},
            {"5.3", "短语模式增加说明与「切回随机密码」入口"},
            {"5.2", "修复切换模式时字符数量显隐不刷新"},
            {"5.1", "新增极简 / 高级 / 专业三档模式"},
            {"5.0", "末位/首尾、重复上限、自定义字符集、短语、预设、历史"},
            {"4.9", "未手动固定数量时，拖长度随机分配各类数量"},
            {"4.8", "每类数量最少 1、合计等于密码长度"},
            {"4.7", "数量组合持久化，修复每次打开随机变化"},
            {"4.6", "单类隐藏数量；多类数量与长度联动"},
            {"4.5", "同批密码自动去重，组合不足提示"},
            {"4.4", "最短密码长度支持 2 位"},
            {"4.3", "小字号可自动三列；每页只提供偶数"},
            {"4.2", "自定义字号 12–36sp；左右翻页可设每页组数"},
            {"4.1", "自动排版恢复三列"},
            {"4.0", "结果排版自适应（1–2 列）"},
            {"3.9", "显示调整为可点按循环的状态按钮"},
            {"3.8", "点密码即复制；显示调整收进对话框"},
            {"3.7", "字号 / 每排 / 方向可切换"},
            {"3.6", "密码字号加大；显示方式可切换"},
            {"3.5", "修复长度/组数滑杆越界"},
            {"3.4", "结果全部内联显示；左右边距加宽"},
            {"3.3", "滑杆手感优化"},
            {"3.2", "折叠结果，修复双滚动条冲突"},
            {"3.1", "短密码双列网格"},
            {"3.0", "设置页三主题；每字符必含数量；结果全显"},
            {"2.1", "修复切主题丢结果、数字越界、浅色对比度"},
            {"2.0", "极简双主题；悬浮生成；每类字符数量"},
            {"1.2", "首个可用版本"}
    };
    private static final int MIN_LEN = 2;
    private static final int MAX_LEN = 100;
    private static final int MIN_COUNT = 1;
    private static final int MAX_COUNT = 50;

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private static final String[] TYPE_NAMES = {"大写字母", "小写字母", "数字", "符号"};
    private static final String[] TYPE_SAMPLES = {"A – Z", "a – z", "0 – 9", "! @ # …"};

    private final Config cfg = new Config();
    private final List<String> results = new ArrayList<>();
    private final int[] lastFixed = new int[4];
    private final EditText[] typeFields = new EditText[4];
    private final TextView[] typeUnits = new TextView[4];
    private final Switch[] typeSwitches = new Switch[4];
    private final LinearLayout[] typeRows = new LinearLayout[4];

    private boolean syncing;
    private boolean advancedOpen;
    private String themeMode = "system";
    private int uiMode = 1;
    private final TextView[] modeChips = new TextView[3];
    private LinearLayout advancedSection;
    private LinearLayout displayRow;
    private int fontSize = 0;
    private int pageSize = 0;
    private int scrollDir = 0;
    private boolean manualComposition;
    private boolean luckyMode;
    private int luckyParts = 2;
    private LinearLayout luckySection;
    private final TextView[] luckyChips = new TextView[3];
    private Switch swLucky;
    private final SecureRandom uiRandom = new SecureRandom();

    /** 吉祥 / 谐音数字片段。 */
    private static final String[] LUCKY_FRAGMENTS = {
            "520", "521", "1314", "3344", "888", "666", "168", "518",
            "886", "9950", "7752", "1315", "2013", "520520", "1314520", "5201314"
    };
    private TextView sizeChip;
    private TextView dirChip;
    private TextView pageChip;
    private FrameLayout rootContainer;
    private View settingsOverlay;
    private LinearLayout requiredEntriesList;
    private LinearLayout requiredBlock;
    private TextView typesTip;
    private TextView manualChip;
    private LinearLayout lengthSection;
    private LinearLayout typesSection;
    private LinearLayout phraseSection;
    private Switch swAmbiguous;
    private Switch swAdjacent;
    private Switch swAnyRepeat;
    private Switch swFirstLetter;
    private Switch swFirstLastDifferent;
    private Switch swPhrase;
    private Switch swPhraseCapitalize;
    private Switch swPhraseAddNumber;
    private TextView[] lastTypeChips = new TextView[4];
    private TextView[] separatorChips = new TextView[5];
    private EditText maxRepeatField;
    private EditText customUpperField;
    private EditText customLowerField;
    private EditText customDigitField;
    private EditText phraseWordsField;
    private SeekBar phraseWordsSeek;
    private View historyOverlay;
    private TextView historyLabel;
    private final ArrayList<String> history = new ArrayList<String>();
    private View genButton;
    private View bottomFade;

    private ScrollView scrollView;
    private LinearLayout resultBlock;
    private LinearLayout resultList;
    private LinearLayout advancedBody;
    private TextView strengthText;
    private TextView metaText;
    private TextView remainingHint;
    private TextView comboHint;
    private TextView advancedArrow;
    private TextView copyAllButton;
    private StrengthBar strengthBar;
    private SeekBar lengthSeek;
    private SeekBar countSeek;
    private EditText lengthField;
    private EditText countField;
    private EditText etRequired;
    private EditText etExclude;
    private EditText etExtra;
    private EditText etSymbols;
    private EditText requiredEachField;

    private interface ValueSink {
        void onValue(int value);
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        themeMode = sp.getString("themeMode", null);
        if (themeMode == null) {
            // 兼容 v2 的 darkMode 布尔；没有则跟随系统
            themeMode = sp.contains("darkMode")
                    ? (sp.getBoolean("darkMode", true) ? "dark" : "light") : "system";
        }
        boolean isDark = resolveDark(themeMode);
        UiKit.applyTheme(isDark);
        setTheme(isDark ? android.R.style.Theme_Material_NoActionBar
                : android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(savedInstanceState);
        applyWindow();
        loadPrefs();
        buildUi();
        syncTypeRowStates();
        refreshRemaining();
        refreshPreview();

        // 切换主题会 recreate：恢复已生成的密码，避免“切主题就换一批密码”
        ArrayList<String> saved = savedInstanceState == null
                ? null : savedInstanceState.getStringArrayList("results");
        if (saved != null && !saved.isEmpty()) {
            results.addAll(saved);
            ArrayList<String> savedHistory = savedInstanceState.getStringArrayList("history");
            if (savedHistory != null) {
                history.clear();
                history.addAll(savedHistory);
                if (historyLabel != null) {
                    historyLabel.setText("生成历史 (" + history.size() + ")");
                }
            }
            render();
            String savedMeta = savedInstanceState.getString("meta");
            if (savedMeta != null && metaText != null) {
                metaText.setText(savedMeta);
            }
            final int scrollY = savedInstanceState.getInt("scrollY", 0);
            if (scrollView != null) {
                scrollView.post(new Runnable() {
                    @Override
                    public void run() {
                        scrollView.scrollTo(0, scrollY);
                    }
                });
            }
        } else {
            ArrayList<String> savedHistory2 = savedInstanceState == null
                    ? null : savedInstanceState.getStringArrayList("history");
            if (savedHistory2 != null) {
                history.clear();
                history.addAll(savedHistory2);
                if (historyLabel != null) {
                    historyLabel.setText("生成历史 (" + history.size() + ")");
                }
            }
            generate();
        }
    }

    private int d(float dp) {
        return UiKit.dp(this, dp);
    }

    private void applyWindow() {
        Window w = getWindow();
        w.setBackgroundDrawable(new ColorDrawable(UiKit.BG));
        if (Build.VERSION.SDK_INT >= 21) {
            if (UiKit.dark) {
                w.setStatusBarColor(UiKit.BG);
                w.setNavigationBarColor(UiKit.BG);
            } else {
                // 浅色底需要深色系统栏图标；API21–22 状态栏、21–25 导航栏无深色图标，退化为深色栏
                boolean lightStatus = Build.VERSION.SDK_INT >= 23;
                boolean lightNav = Build.VERSION.SDK_INT >= 26;
                w.setStatusBarColor(lightStatus ? UiKit.BG : 0xFF334155);
                w.setNavigationBarColor(lightNav ? UiKit.BG : 0xFF334155);
            }
        }
        int flags = 0;
        if (!UiKit.dark) {
            if (Build.VERSION.SDK_INT >= 23) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        w.getDecorView().setSystemUiVisibility(flags);
    }

    private boolean resolveDark(String mode) {
        if ("light".equals(mode)) {
            return false;
        }
        if ("dark".equals(mode)) {
            return true;
        }
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    private void setThemeMode(String mode) {
        String old = themeMode;
        themeMode = mode;
        boolean newDark = resolveDark(mode);
        if (newDark != UiKit.dark) {
            UiKit.applyTheme(newDark);
            savePrefs();
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("themeMode", mode).apply();
            recreate();
            return;
        }
        savePrefs();
        if (settingsOverlay != null && !mode.equals(old)) {
            closeSettings();
            showSettings();
        }
    }

    // ------------------------------------------------------------------ 设置面板

    private void showSettings() {
        if (rootContainer == null || settingsOverlay != null) {
            return;
        }
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(UiKit.BG);
        overlay.setClickable(true);

        ScrollView panelScroll = new ScrollView(this);
        panelScroll.setFillViewport(true);
        overlay.addView(panelScroll, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout panel = UiKit.vbox(this);
        int hp = d(26);
        panel.setPadding(hp, d(18), hp, d(18));
        panelScroll.addView(panel, new ScrollView.LayoutParams(MATCH, WRAP));

        LinearLayout head = UiKit.hbox(this);
        TextView title = UiKit.text(this, "设置", 22, UiKit.TEXT);
        UiKit.medium(title);
        head.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView close = UiKit.iconButton(this, "✕");
        close.setTextSize(16);
        head.addView(close, new LinearLayout.LayoutParams(d(42), d(42)));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeSettings();
            }
        });
        panel.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        addHairline(panel, 10, 0);
        addSection(panel, "外观");
        panel.addView(themeRow("跟随手机自动切换", "system"),
                new LinearLayout.LayoutParams(MATCH, WRAP));
        panel.addView(themeRow("亮色", "light"), new LinearLayout.LayoutParams(MATCH, WRAP));
        panel.addView(themeRow("暗色", "dark"), new LinearLayout.LayoutParams(MATCH, WRAP));

        addHairline(panel, 18, 0);
        addSection(panel, "其他");
        LinearLayout about = UiKit.hbox(this);
        about.setPadding(d(2), d(16), d(2), d(16));
        about.setClickable(true);
        about.setFocusable(true);
        about.setBackground(UiKit.rippleRounded(UiKit.shape(0x00000000, 12, this), 12, this));
        about.addView(UiKit.text(this, "关于密码生成器", 15, UiKit.TEXT),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView aboutVersion = UiKit.text(this, "v" + APP_VERSION, 11, UiKit.MUTED);
        about.addView(aboutVersion, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(aboutVersion, 0, 0, d(10), 0);
        about.addView(UiKit.text(this, "›", 18, UiKit.MUTED),
                new LinearLayout.LayoutParams(WRAP, WRAP));
        about.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAbout();
            }
        });
        panel.addView(about, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView version = UiKit.text(this, "版本 " + APP_VERSION + " · 本地离线生成", 11, UiKit.MUTED);
        panel.addView(version, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(version, 0, d(26), 0, 0);

        rootContainer.addView(overlay, new FrameLayout.LayoutParams(MATCH, MATCH));
        settingsOverlay = overlay;
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(160).start();
    }

    private void addSection(LinearLayout parent, String text) {
        TextView label = UiKit.label(this, text);
        parent.addView(label, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(label, 0, d(18), 0, d(2));
    }

    private View themeRow(String label, final String mode) {
        LinearLayout row = UiKit.hbox(this);
        row.setPadding(d(2), d(14), d(2), d(14));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(UiKit.rippleRounded(UiKit.shape(0x00000000, 12, this), 12, this));
        row.addView(UiKit.text(this, label, 15, UiKit.TEXT),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        boolean selected = mode.equals(themeMode);
        TextView check = UiKit.text(this, selected ? "✓" : "", 17, UiKit.ACCENT);
        check.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        row.addView(check, new LinearLayout.LayoutParams(d(28), WRAP));
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setThemeMode(mode);
            }
        });
        return row;
    }

    private void closeSettings() {
        if (settingsOverlay == null) {
            return;
        }
        final View overlay = settingsOverlay;
        settingsOverlay = null;
        overlay.animate().alpha(0f).setDuration(140).withEndAction(new Runnable() {
            @Override
            public void run() {
                ViewGroup parent = overlay.getParent() instanceof ViewGroup
                        ? (ViewGroup) overlay.getParent() : null;
                if (parent != null) {
                    parent.removeView(overlay);
                }
            }
        }).start();
    }

    @Override
    public void onBackPressed() {
        if (settingsOverlay != null) {
            closeSettings();
            return;
        }
        if (historyOverlay != null) {
            closeHistory();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if ("system".equals(themeMode)) {
            boolean dark = (newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            if (dark != UiKit.dark) {
                UiKit.applyTheme(dark);
                recreate();
            }
        }
    }

    // ------------------------------------------------------------------ 必含字符

    private void showAddRequiredDialog() {
        final EditText input = UiKit.input(this, "输入一个字符，例如 A、7、!", "");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1)});
        FrameLayout box = new FrameLayout(this);
        int hp = d(24);
        box.setPadding(hp, d(8), hp, 0);
        box.addView(input, new FrameLayout.LayoutParams(MATCH, WRAP));
        new AlertDialog.Builder(this)
                .setTitle("添加必含字符")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("添加", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String raw = input.getText().toString();
                        if (raw.length() == 0) {
                            toast("请输入一个字符");
                            return;
                        }
                        char ch = raw.charAt(0);
                        if (ch == ';' || ch == '=' || ch == ' ') {
                            toast("不能使用 ; = 或空格");
                            return;
                        }
                        LinkedHashMap<Character, Integer> map = parseRequiredEntries(cfg.requiredEntries);
                        Integer old = map.get(Character.valueOf(ch));
                        map.put(Character.valueOf(ch),
                                Integer.valueOf(old == null ? 1 : old.intValue() + 1));
                        cfg.requiredEntries = serializeRequiredEntries(map);
                        ensureCompositionConsistent();
                        updateLengthUiSilent();
                        refreshRequiredEntriesUi();
                        refreshRemaining();
                        refreshPreview();
                        savePrefs();
                    }
                })
                .show();
    }

    private void refreshRequiredEntriesUi() {
        if (requiredEntriesList == null) {
            return;
        }
        requiredEntriesList.removeAllViews();
        LinkedHashMap<Character, Integer> map = parseRequiredEntries(cfg.requiredEntries);
        if (map.isEmpty()) {
            TextView empty = UiKit.text(this, "还没有添加，点右侧「＋ 添加」", 12, UiKit.MUTED);
            empty.setPadding(0, d(10), 0, d(10));
            requiredEntriesList.addView(empty, new LinearLayout.LayoutParams(MATCH, WRAP));
            return;
        }
        boolean first = true;
        for (Map.Entry<Character, Integer> entry : map.entrySet()) {
            if (!first) {
                addHairline(requiredEntriesList, 0, 0);
            }
            first = false;
            requiredEntriesList.addView(requiredEntryRow(entry.getKey(), entry.getValue().intValue()),
                    new LinearLayout.LayoutParams(MATCH, WRAP));
        }
    }

    private View requiredEntryRow(final char ch, final int count) {
        LinearLayout row = UiKit.hbox(this);
        row.setPadding(0, d(10), 0, d(10));

        TextView chView = UiKit.text(this, String.valueOf(ch), 17, UiKit.TEXT);
        UiKit.mono(chView);
        row.addView(chView, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView minus = stepChip("−");
        TextView value = UiKit.text(this, String.valueOf(count), 16, UiKit.ACCENT);
        value.setGravity(Gravity.CENTER);
        TextView plus = stepChip("＋");
        TextView remove = stepChip("✕");
        remove.setTextSize(13);
        remove.setTextColor(UiKit.MUTED);

        row.addView(minus, new LinearLayout.LayoutParams(d(32), d(32)));
        row.addView(value, new LinearLayout.LayoutParams(d(34), d(32)));
        row.addView(plus, new LinearLayout.LayoutParams(d(32), d(32)));
        UiKit.margins(minus, 0, 0, d(4), 0);
        UiKit.margins(plus, d(4), 0, d(12), 0);
        row.addView(remove, new LinearLayout.LayoutParams(d(32), d(32)));

        minus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                updateRequiredCount(ch, count - 1);
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                updateRequiredCount(ch, count + 1);
            }
        });
        remove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                updateRequiredCount(ch, 0);
            }
        });
        return row;
    }

    private TextView stepChip(String label) {
        TextView t = UiKit.text(this, label, 18, UiKit.TEXT);
        t.setGravity(Gravity.CENTER);
        t.setBackground(UiKit.rippleCircle(UiKit.circle(UiKit.SURFACE_2, this), this));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    private void updateRequiredCount(char ch, int count) {
        LinkedHashMap<Character, Integer> map = parseRequiredEntries(cfg.requiredEntries);
        if (count <= 0) {
            map.remove(Character.valueOf(ch));
        } else {
            map.put(Character.valueOf(ch), Integer.valueOf(Math.min(count, MAX_LEN)));
        }
        cfg.requiredEntries = serializeRequiredEntries(map);
        ensureCompositionConsistent();
        updateLengthUiSilent();
        refreshRequiredEntriesUi();
        refreshRemaining();
        refreshPreview();
        savePrefs();
    }

    private static LinkedHashMap<Character, Integer> parseRequiredEntries(String raw) {
        LinkedHashMap<Character, Integer> map = new LinkedHashMap<Character, Integer>();
        if (raw == null || raw.length() == 0) {
            return map;
        }
        String[] parts = raw.split(";");
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i].trim();
            if (part.length() < 3) {
                continue;
            }
            int eq = part.indexOf('=');
            if (eq != 1) {
                continue;
            }
            char ch = part.charAt(0);
            try {
                int n = Integer.parseInt(part.substring(eq + 1));
                if (n > 0) {
                    Integer old = map.get(Character.valueOf(ch));
                    map.put(Character.valueOf(ch),
                            Integer.valueOf(old == null ? n : old.intValue() + n));
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return map;
    }

    private static String serializeRequiredEntries(LinkedHashMap<Character, Integer> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Character, Integer> entry : map.entrySet()) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(entry.getKey().charValue()).append('=').append(entry.getValue().intValue());
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ 界面搭建

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        rootContainer = root;
        root.setBackgroundColor(UiKit.BG);

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(UiKit.BG);
        LinearLayout content = UiKit.vbox(this);
        int hp = d(26);
        content.setPadding(hp, d(16), hp, d(152));
        scrollView.addView(content, new LinearLayout.LayoutParams(MATCH, WRAP));
        root.addView(scrollView, new FrameLayout.LayoutParams(MATCH, MATCH));

        buildHeader(content);
        buildModeSelector(content);
        buildResults(content);
        lengthSection = UiKit.vbox(this);
        buildLengthControl(lengthSection);
        content.addView(lengthSection, new LinearLayout.LayoutParams(MATCH, WRAP));
        buildCountControl(content);
        phraseSection = buildPhraseSection();
        content.addView(phraseSection, new LinearLayout.LayoutParams(MATCH, WRAP));
        luckySection = buildLuckySection();
        content.addView(luckySection, new LinearLayout.LayoutParams(MATCH, WRAP));
        typesSection = UiKit.vbox(this);
        buildTypes(typesSection);
        content.addView(typesSection, new LinearLayout.LayoutParams(MATCH, WRAP));
        advancedSection = UiKit.vbox(this);
        buildAdvanced(advancedSection);
        content.addView(advancedSection, new LinearLayout.LayoutParams(MATCH, WRAP));
        buildFooter(content);
        updatePhraseUi();

        // 底部渐隐，让悬浮按钮和内容有层次
        bottomFade = new View(this);
        bottomFade.setBackground(UiKit.verticalFade(UiKit.withAlpha(UiKit.BG, 0), UiKit.BG));
        FrameLayout.LayoutParams fadeLp = new FrameLayout.LayoutParams(MATCH, d(118));
        fadeLp.gravity = Gravity.BOTTOM;
        root.addView(bottomFade, fadeLp);

        // 悬浮生成按钮（固定在底部）
        genButton = UiKit.primaryButton(this, "生成密码");
        FrameLayout.LayoutParams genLp = new FrameLayout.LayoutParams(MATCH, d(56));
        genLp.gravity = Gravity.BOTTOM;
        genLp.leftMargin = d(20);
        genLp.rightMargin = d(20);
        genLp.bottomMargin = d(22);
        genButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                generate();
            }
        });
        root.addView(genButton, genLp);

        // 键盘弹出时隐藏悬浮按钮与渐隐，避免挡住正在编辑的输入框
        root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                Rect frame = new Rect();
                root.getWindowVisibleDisplayFrame(frame);
                int hidden = root.getRootView().getHeight() - frame.bottom;
                boolean imeOpen = hidden > d(140);
                int target = imeOpen ? View.GONE : View.VISIBLE;
                if (genButton != null && genButton.getVisibility() != target) {
                    genButton.setVisibility(target);
                    if (bottomFade != null) {
                        bottomFade.setVisibility(target);
                    }
                }
            }
        });

        setContentView(root);
    }

    private void buildHeader(LinearLayout parent) {
        LinearLayout row = UiKit.hbox(this);
        LinearLayout col = UiKit.vbox(this);
        TextView title = UiKit.text(this, "密码生成器", 20, UiKit.TEXT);
        UiKit.medium(title);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(title, new LinearLayout.LayoutParams(MATCH, WRAP));
        TextView sub = UiKit.text(this, "离线生成 · SecureRandom", 11, UiKit.MUTED);
        col.addView(sub, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(sub, 0, d(3), 0, 0);
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView settings = UiKit.text(this, "设置", 12, UiKit.TEXT_2);
        settings.setGravity(Gravity.CENTER);
        settings.setPadding(d(14), d(9), d(14), d(9));
        settings.setBackground(UiKit.rippleRounded(UiKit.shape(UiKit.SURFACE_2, 999, this), 999, this));
        settings.setClickable(true);
        settings.setFocusable(true);
        settings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettings();
            }
        });
        row.addView(settings, new LinearLayout.LayoutParams(WRAP, WRAP));

        parent.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(row, 0, 0, 0, d(24));
    }

    private void buildModeSelector(LinearLayout parent) {
        LinearLayout row = UiKit.hbox(this);
        row.addView(UiKit.text(this, "模式", 11, UiKit.MUTED),
                new LinearLayout.LayoutParams(d(34), WRAP));
        String[] labels = {"极简", "高级", "专业"};
        for (int i = 0; i < labels.length; i++) {
            final int mode = i;
            TextView chip = stateChip();
            chip.setText(labels[i]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    setUiMode(mode);
                }
            });
            modeChips[i] = chip;
            row.addView(chip, new LinearLayout.LayoutParams(WRAP, WRAP));
            if (i > 0) {
                UiKit.margins(chip, d(8), 0, 0, 0);
            }
        }
        parent.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(row, 0, 0, 0, d(20));
        refreshModeChips();
    }

    private void refreshModeChips() {
        for (int i = 0; i < modeChips.length; i++) {
            applyDisplayChip(modeChips[i], i == uiMode);
        }
    }

    private void setUiMode(int mode) {
        uiMode = clamp(mode, 0, 2);
        if (uiMode == 2) {
            advancedOpen = true;
        }
        refreshModeChips();
        updatePhraseUi();
        syncTypeRowStates();
        refreshRemaining();
        applyAdvancedState();
        savePrefs();
    }

    private void buildResults(LinearLayout parent) {
        resultBlock = UiKit.vbox(this);

        LinearLayout head = UiKit.hbox(this);
        head.addView(UiKit.label(this, "生成结果"), new LinearLayout.LayoutParams(0, WRAP, 1f));
        strengthText = UiKit.text(this, "", 12, UiKit.TEXT_2);
        head.addView(strengthText, new LinearLayout.LayoutParams(WRAP, WRAP));
        resultBlock.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        strengthBar = new StrengthBar(this);
        resultBlock.addView(strengthBar, new LinearLayout.LayoutParams(MATCH, d(2)));
        UiKit.margins(strengthBar, 0, d(12), 0, 0);

        resultList = UiKit.vbox(this);
        resultBlock.addView(resultList, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(resultList, 0, d(4), 0, 0);

        LinearLayout foot = UiKit.hbox(this);
        metaText = UiKit.text(this, "", 11, UiKit.MUTED);
        foot.addView(metaText, new LinearLayout.LayoutParams(0, WRAP, 1f));
        copyAllButton = UiKit.text(this, "复制全部", 12, UiKit.ACCENT);
        copyAllButton.setPadding(d(10), d(10), 0, d(10));
        copyAllButton.setClickable(true);
        copyAllButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyAll();
            }
        });
        foot.addView(copyAllButton, new LinearLayout.LayoutParams(WRAP, WRAP));
        resultBlock.addView(foot, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(foot, 0, d(10), 0, 0);

        displayRow = UiKit.hbox(this);
        LinearLayout showRow = displayRow;
        showRow.addView(UiKit.text(this, "显示", 11, UiKit.MUTED),
                new LinearLayout.LayoutParams(d(34), WRAP));
        sizeChip = stateChip();
        dirChip = stateChip();
        pageChip = stateChip();
        sizeChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showFontDialog();
            }
        });
        dirChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleScrollDir();
            }
        });
        pageChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cyclePageSize();
            }
        });
        showRow.addView(sizeChip, new LinearLayout.LayoutParams(WRAP, WRAP));
        showRow.addView(dirChip, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(dirChip, d(6), 0, 0, 0);
        showRow.addView(pageChip, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(pageChip, d(6), 0, 0, 0);
        TextView autoTip = UiKit.text(this, "自动排布", 10, UiKit.MUTED);
        showRow.addView(autoTip, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(autoTip, d(8), 0, 0, 0);
        resultBlock.addView(showRow, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(showRow, 0, d(10), 0, 0);
        refreshDisplayChips();

        parent.addView(resultBlock, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(resultBlock, 0, 0, 0, d(26));
    }

    private void buildLengthControl(LinearLayout parent) {
        LinearLayout row = UiKit.hbox(this);
        TextView lab = UiKit.text(this, "密码长度", 13, UiKit.TEXT_2);
        row.addView(lab, new LinearLayout.LayoutParams(0, WRAP, 1f));

        lengthField = UiKit.numberEdit(this, 28, 80, UiKit.ACCENT);
        UiKit.medium(lengthField);
        setFieldText(lengthField, cfg.length);
        row.addView(lengthField, new LinearLayout.LayoutParams(d(80), WRAP));
        attachNumberWatcher(lengthField, MIN_LEN, MAX_LEN, new ValueSink() {
            @Override
            public void onValue(int value) {
                applyLength(value);
            }
        });

        TextView unit = UiKit.text(this, "位", 12, UiKit.MUTED);
        row.addView(unit, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(unit, d(4), 0, 0, 0);

        parent.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));

        lengthSeek = new SeekBar(this);
        lengthSeek.setMax(MAX_LEN - MIN_LEN);
        lengthSeek.setProgress(clamp(cfg.length, MIN_LEN, MAX_LEN) - MIN_LEN);
        UiKit.tintSeekBar(lengthSeek);
        makeSliderFriendly(lengthSeek);
        lengthSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncing) {
                    return;
                }
                applyLength(progress + MIN_LEN);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        parent.addView(lengthSeek, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(lengthSeek, 0, d(4), 0, d(18));
    }

    private void buildCountControl(LinearLayout parent) {
        LinearLayout row = UiKit.hbox(this);
        TextView lab = UiKit.text(this, "生成组数", 13, UiKit.TEXT_2);
        row.addView(lab, new LinearLayout.LayoutParams(0, WRAP, 1f));

        countField = UiKit.numberEdit(this, 28, 80, UiKit.ACCENT);
        UiKit.medium(countField);
        setFieldText(countField, cfg.count);
        row.addView(countField, new LinearLayout.LayoutParams(d(80), WRAP));
        attachNumberWatcher(countField, MIN_COUNT, MAX_COUNT, new ValueSink() {
            @Override
            public void onValue(int value) {
                applyCount(value);
            }
        });

        TextView unit = UiKit.text(this, "组", 12, UiKit.MUTED);
        row.addView(unit, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(unit, d(4), 0, 0, 0);

        parent.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));

        countSeek = new SeekBar(this);
        countSeek.setMax(MAX_COUNT - MIN_COUNT);
        countSeek.setProgress(clamp(cfg.count, MIN_COUNT, MAX_COUNT) - MIN_COUNT);
        UiKit.tintSeekBar(countSeek);
        makeSliderFriendly(countSeek);
        countSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncing) {
                    return;
                }
                applyCount(progress + MIN_COUNT);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        parent.addView(countSeek, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(countSeek, 0, d(4), 0, d(6));

        TextView hint = UiKit.text(this, "长度与组数：拖动滑杆，或点按数字直接输入", 10, UiKit.MUTED);
        parent.addView(hint, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(hint, 0, 0, 0, d(2));

        comboHint = UiKit.text(this, "", 10, UiKit.MUTED);
        parent.addView(comboHint, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(comboHint, 0, d(2), 0, d(26));
    }

    private void buildTypes(LinearLayout parent) {
        LinearLayout head = UiKit.hbox(this);
        head.addView(UiKit.label(this, "字符组成"), new LinearLayout.LayoutParams(0, WRAP, 1f));
        manualChip = stateChip();
        manualChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleCompositionMode();
            }
        });
        head.addView(manualChip, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(manualChip, 0, 0, d(8), 0);
        remainingHint = UiKit.text(this, "", 11, UiKit.MUTED);
        head.addView(remainingHint, new LinearLayout.LayoutParams(WRAP, WRAP));
        parent.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        typesTip = UiKit.text(this, "每类至少 1 个，数量合计 = 密码长度", 11, UiKit.MUTED);
        parent.addView(typesTip, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(typesTip, 0, d(4), 0, d(4));

        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                addHairline(parent, 0, 0);
            }
            LinearLayout row = buildTypeRow(i);
            parent.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
            typeRows[i] = row;
        }

        addHairline(parent, 14, 6);
        requiredBlock = UiKit.vbox(this);
        parent.addView(requiredBlock, new LinearLayout.LayoutParams(MATCH, WRAP));
        LinearLayout reqHead = UiKit.hbox(this);
        reqHead.addView(UiKit.text(this, "必须包含的字符", 13, UiKit.TEXT_2),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView add = UiKit.text(this, "＋ 添加", 12, UiKit.ACCENT);
        add.setPadding(d(10), d(8), 0, d(8));
        add.setClickable(true);
        add.setFocusable(true);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAddRequiredDialog();
            }
        });
        reqHead.addView(add, new LinearLayout.LayoutParams(WRAP, WRAP));
        requiredBlock.addView(reqHead, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView reqTip = UiKit.text(this, "每个字符可单独设置至少出现几次", 11, UiKit.MUTED);
        requiredBlock.addView(reqTip, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(reqTip, 0, d(2), 0, d(4));

        requiredEntriesList = UiKit.vbox(this);
        requiredBlock.addView(requiredEntriesList, new LinearLayout.LayoutParams(MATCH, WRAP));
        refreshRequiredEntriesUi();
    }

    private LinearLayout buildTypeRow(final int idx) {
        LinearLayout row = UiKit.hbox(this);
        row.setPadding(0, d(12), 0, d(12));

        View dot = new View(this);
        dot.setBackground(UiKit.circle(typeColor(idx), this));
        row.addView(dot, new LinearLayout.LayoutParams(d(8), d(8)));
        UiKit.margins(dot, 0, 0, d(12), 0);

        LinearLayout col = UiKit.vbox(this);
        TextView name = UiKit.text(this, TYPE_NAMES[idx], 15, UiKit.TEXT);
        col.addView(name, new LinearLayout.LayoutParams(MATCH, WRAP));
        TextView sample = UiKit.text(this, TYPE_SAMPLES[idx], 10, UiKit.MUTED);
        col.addView(sample, new LinearLayout.LayoutParams(MATCH, WRAP));
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(isTypeOn(idx));
        UiKit.tintSwitch(sw);
        row.addView(sw, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(sw, 0, 0, d(12), 0);
        typeSwitches[idx] = sw;

        EditText field = UiKit.numberEdit(this, 20, 44, UiKit.TEXT);
        setFieldText(field, Math.max(0, fixedOf(idx)));
        row.addView(field, new LinearLayout.LayoutParams(d(44), WRAP));
        attachNumberWatcher(field, 1, MAX_LEN, new ValueSink() {
            @Override
            public void onValue(int value) {
                applyFixed(idx, value);
            }
        });
        typeFields[idx] = field;

        TextView unit = UiKit.text(this, "个", 11, UiKit.MUTED);
        typeUnits[idx] = unit;
        row.addView(unit, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(unit, d(2), 0, 0, 0);

        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (syncing) {
                    return;
                }
                setTypeEnabled(idx, isChecked);
            }
        });
        return row;
    }

    private LinearLayout buildLuckySection() {
        LinearLayout box = UiKit.vbox(this);
        LinearLayout head = UiKit.hbox(this);
        head.addView(UiKit.label(this, "吉祥数字"), new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView back = stateChip();
        back.setText("切回随机密码");
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                applyLuckyMode(false);
            }
        });
        head.addView(back, new LinearLayout.LayoutParams(WRAP, WRAP));
        box.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView note = UiKit.text(this,
                "用 520、1314、888、666、168 等吉祥/谐音数字随机拼接；强度低，容易被猜到",
                11, UiKit.MUTED);
        box.addView(note, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(note, 0, d(4), 0, d(8));

        TextView partsLabel = UiKit.text(this, "拼接段数", 13, UiKit.TEXT_2);
        box.addView(partsLabel, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(partsLabel, 0, d(4), 0, d(6));
        LinearLayout partsRow = UiKit.hbox(this);
        String[] labels = {"1 段", "2 段", "3 段"};
        for (int i = 0; i < labels.length; i++) {
            final int parts = i + 1;
            TextView chip = stateChip();
            chip.setText(labels[i]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    luckyParts = parts;
                    refreshLuckyChips();
                    refreshPreview();
                    savePrefs();
                }
            });
            luckyChips[i] = chip;
            partsRow.addView(chip, new LinearLayout.LayoutParams(WRAP, WRAP));
            if (i > 0) {
                UiKit.margins(chip, d(8), 0, 0, 0);
            }
        }
        box.addView(partsRow, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView hint = UiKit.text(this,
                "「520」我爱你 · 「1314」一生一世 · 「888」发发发 · 「168」一路发", 11, UiKit.MUTED);
        box.addView(hint, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(hint, 0, d(12), 0, d(4));

        refreshLuckyChips();
        box.setVisibility(View.GONE);
        return box;
    }

    private void refreshLuckyChips() {
        for (int i = 0; i < luckyChips.length; i++) {
            applyDisplayChip(luckyChips[i], (i + 1) == luckyParts);
        }
    }

    private void applyLuckyMode(boolean enabled) {
        luckyMode = enabled;
        if (enabled) {
            cfg.passphrase = false;
        }
        syncing = true;
        if (swLucky != null) {
            swLucky.setChecked(enabled);
        }
        if (swPhrase != null) {
            swPhrase.setChecked(cfg.passphrase);
        }
        syncing = false;
        updatePhraseUi();
        refreshRemaining();
        refreshPreview();
        savePrefs();
        if (enabled) {
            generate();
        }
    }

    private LinearLayout buildPhraseSection() {
        LinearLayout box = UiKit.vbox(this);
        LinearLayout head = UiKit.hbox(this);
        head.addView(UiKit.label(this, "短语设置"), new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView back = stateChip();
        back.setText("切回随机密码");
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                applyPhraseMode(false);
            }
        });
        head.addView(back, new LinearLayout.LayoutParams(WRAP, WRAP));
        box.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView phraseTip = UiKit.text(this, "短语模式下长度与字符组成不适用，已隐藏",
                11, UiKit.MUTED);
        box.addView(phraseTip, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(phraseTip, 0, d(4), 0, d(6));

        LinearLayout wordsRow = UiKit.hbox(this);
        wordsRow.addView(UiKit.text(this, "单词数量", 13, UiKit.TEXT_2),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        phraseWordsField = UiKit.numberEdit(this, 26, 64, UiKit.ACCENT);
        UiKit.medium(phraseWordsField);
        setFieldText(phraseWordsField, cfg.phraseWords);
        wordsRow.addView(phraseWordsField, new LinearLayout.LayoutParams(d(64), WRAP));
        attachNumberWatcher(phraseWordsField, 2, 10, new ValueSink() {
            @Override
            public void onValue(int value) {
                applyPhraseWords(value);
            }
        });
        TextView unit = UiKit.text(this, "个词", 12, UiKit.MUTED);
        wordsRow.addView(unit, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(unit, d(4), 0, 0, 0);
        box.addView(wordsRow, new LinearLayout.LayoutParams(MATCH, WRAP));

        phraseWordsSeek = new SeekBar(this);
        phraseWordsSeek.setMax(10 - 2);
        phraseWordsSeek.setProgress(clamp(cfg.phraseWords, 2, 10) - 2);
        UiKit.tintSeekBar(phraseWordsSeek);
        makeSliderFriendly(phraseWordsSeek);
        phraseWordsSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncing) {
                    return;
                }
                applyPhraseWords(progress + 2);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        box.addView(phraseWordsSeek, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(phraseWordsSeek, 0, d(4), 0, d(10));

        TextView sepLabel = UiKit.text(this, "分隔符", 13, UiKit.TEXT_2);
        box.addView(sepLabel, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(sepLabel, 0, d(6), 0, d(6));
        LinearLayout sepRow = UiKit.hbox(this);
        String[] seps = {"-", ".", "_", "空格", "无"};
        String[] values = {"-", ".", "_", " ", ""};
        for (int i = 0; i < seps.length; i++) {
            final String value = values[i];
            TextView chip = stateChip();
            chip.setText(seps[i]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    cfg.phraseSeparator = value;
                    refreshSeparatorChips();
                    refreshPreview();
                    savePrefs();
                }
            });
            separatorChips[i] = chip;
            sepRow.addView(chip, new LinearLayout.LayoutParams(WRAP, WRAP));
            if (i > 0) {
                UiKit.margins(chip, d(8), 0, 0, 0);
            }
        }
        box.addView(sepRow, new LinearLayout.LayoutParams(MATCH, WRAP));

        swPhraseCapitalize = switchRow(box, "首字母大写", "每个单词首字母大写",
                cfg.phraseCapitalize, new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        if (syncing) {
                            return;
                        }
                        cfg.phraseCapitalize = checked;
                        onCfgChanged();
                    }
                });
        swPhraseAddNumber = switchRow(box, "末尾加数字", "短语末尾追加一个 0-9 数字",
                cfg.phraseAddNumber, new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        if (syncing) {
                            return;
                        }
                        cfg.phraseAddNumber = checked;
                        onCfgChanged();
                    }
                });

        refreshSeparatorChips();
        box.setVisibility(cfg.passphrase ? View.VISIBLE : View.GONE);
        return box;
    }

    private void updatePhraseUi() {
        boolean phrase = cfg.passphrase;
        boolean lucky = luckyMode;
        boolean minimal = uiMode < 1;
        if (lengthSection != null) {
            lengthSection.setVisibility((phrase || lucky) ? View.GONE : View.VISIBLE);
        }
        if (typesSection != null) {
            typesSection.setVisibility((phrase || lucky) ? View.GONE : View.VISIBLE);
        }
        if (luckySection != null) {
            luckySection.setVisibility(lucky ? View.VISIBLE : View.GONE);
        }
        if (typesTip != null) {
            typesTip.setVisibility(minimal ? View.GONE : View.VISIBLE);
        }
        if (requiredBlock != null) {
            requiredBlock.setVisibility(minimal ? View.GONE : View.VISIBLE);
        }
        if (remainingHint != null) {
            remainingHint.setVisibility(minimal ? View.GONE : View.VISIBLE);
        }
        if (phraseSection != null) {
            phraseSection.setVisibility(phrase ? View.VISIBLE : View.GONE);
        }
        if (displayRow != null) {
            displayRow.setVisibility(minimal ? View.GONE : View.VISIBLE);
        }
        if (advancedSection != null) {
            advancedSection.setVisibility(minimal ? View.GONE : View.VISIBLE);
        }
        if (comboHint != null) {
            comboHint.setVisibility((phrase || lucky || minimal) ? View.GONE : View.VISIBLE);
        }
    }

    private void applyPhraseMode(boolean enabled) {
        cfg.passphrase = enabled;
        if (enabled) {
            luckyMode = false;
        }
        syncing = true;
        if (swPhrase != null) {
            swPhrase.setChecked(enabled);
        }
        if (swLucky != null) {
            swLucky.setChecked(luckyMode);
        }
        syncing = false;
        updatePhraseUi();
        refreshRemaining();
        refreshPreview();
        savePrefs();
        generate();
    }

    private void applyPhraseWords(int value) {
        cfg.phraseWords = clamp(value, 2, 10);
        syncing = true;
        if (phraseWordsSeek != null) {
            phraseWordsSeek.setProgress(cfg.phraseWords - 2);
        }
        setFieldText(phraseWordsField, cfg.phraseWords);
        syncing = false;
        refreshPreview();
        savePrefs();
    }

    private void refreshSeparatorChips() {
        if (separatorChips == null) {
            return;
        }
        for (int i = 0; i < separatorChips.length; i++) {
            TextView chip = separatorChips[i];
            if (chip == null) {
                continue;
            }
            String value = new String[]{"-", ".", "_", " ", ""}[i];
            boolean selected = value.equals(cfg.phraseSeparator);
            applyDisplayChip(chip, selected);
        }
    }

    private void buildAdvanced(LinearLayout parent) {
        addHairline(parent, 18, 0);

        LinearLayout head = UiKit.hbox(this);
        head.setPadding(0, d(16), 0, d(16));
        head.setClickable(true);
        head.setFocusable(true);
        head.addView(UiKit.text(this, "更多选项", 14, UiKit.TEXT),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        advancedArrow = UiKit.text(this, "⌄", 16, UiKit.MUTED);
        head.addView(advancedArrow, new LinearLayout.LayoutParams(WRAP, WRAP));
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                advancedOpen = !advancedOpen;
                applyAdvancedState();
                savePrefs();
            }
        });
        parent.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        advancedBody = UiKit.vbox(this);
        parent.addView(advancedBody, new LinearLayout.LayoutParams(MATCH, WRAP));

        swAmbiguous = switchRow(advancedBody, "排除易混淆字符", "去掉 0 O o 1 l I | 等容易看错的字符",
                cfg.excludeAmbiguous, new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        if (syncing) {
                            return;
                        }
                        cfg.excludeAmbiguous = checked;
                        onCfgChanged();
                    }
                });
        swAdjacent = switchRow(advancedBody, "避免连续重复字符", "相邻两位字符不相同", cfg.noAdjacentRepeat,
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        if (syncing) {
                            return;
                        }
                        cfg.noAdjacentRepeat = checked;
                        onCfgChanged();
                    }
                });
        swAnyRepeat = switchRow(advancedBody, "全程字符不重复", "同一个字符在密码中只出现一次", cfg.noAnyRepeat,
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        if (syncing) {
                            return;
                        }
                        cfg.noAnyRepeat = checked;
                        onCfgChanged();
                    }
                });
        swFirstLetter = switchRow(advancedBody, "第一位必须是字母", "密码以 A-Z 或 a-z 开头", cfg.firstMustBeLetter,
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        if (syncing) {
                            return;
                        }
                        cfg.firstMustBeLetter = checked;
                        onCfgChanged();
                    }
                });

        addHairline(advancedBody, 8, 0);

        etExtra = inputRow(advancedBody, "额外加入字符",
                "可加入中文或特殊符号，例如 ★ ￥，可留空", cfg.extraChars);
        etExclude = inputRow(advancedBody, "排除字符",
                "例如 O0Il1，这些字符绝不出现", cfg.excludeChars);
        etSymbols = inputRow(advancedBody, "自定义符号集",
                "留空使用默认 !@#$%^&*()-_=+[]{};:,.<>?/~", cfg.customSymbols);
        attachInputWatcher(etExtra);
        attachInputWatcher(etExclude);
        attachInputWatcher(etSymbols);

        buildAdvancedExtras(advancedBody);

        TextView hint = UiKit.text(this,
                "提示：配比越满剩余越少；无法生成时会提示放宽条件。", 11, UiKit.MUTED);
        advancedBody.addView(hint, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(hint, 0, d(14), 0, d(6));

        applyAdvancedState();
    }

    private void buildAdvancedExtras(LinearLayout body) {
        addHairline(body, 16, 4);
        body.addView(UiKit.label(this, "位置与重复"), new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout lastRow = UiKit.hbox(this);
        lastRow.addView(UiKit.text(this, "末位规则", 13, UiKit.TEXT_2),
                new LinearLayout.LayoutParams(d(64), WRAP));
        String[] labels = {"不限", "字母", "数字", "符号"};
        for (int i = 0; i < 4; i++) {
            final int type = i - 1;
            TextView chip = stateChip();
            chip.setText(labels[i]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (type == 0 && !(cfg.useUpper || cfg.useLower)) {
                        toast("请先启用大写或小写字母");
                        return;
                    }
                    if (type == 1 && !cfg.useDigits) {
                        toast("请先启用数字");
                        return;
                    }
                    if (type == 2 && !cfg.useSymbols) {
                        toast("请先启用符号");
                        return;
                    }
                    cfg.lastCharType = type;
                    refreshLastTypeChips();
                    refreshPreview();
                    savePrefs();
                }
            });
            lastTypeChips[i] = chip;
            lastRow.addView(chip, new LinearLayout.LayoutParams(WRAP, WRAP));
            if (i > 0) {
                UiKit.margins(chip, d(8), 0, 0, 0);
            }
        }
        body.addView(lastRow, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(lastRow, 0, d(12), 0, 0);
        refreshLastTypeChips();

        swFirstLastDifferent = switchRow(body, "首尾不能相同", "第一位和最后一位不能是同一个字符",
                cfg.firstLastDifferent, new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        if (syncing) {
                            return;
                        }
                        cfg.firstLastDifferent = checked;
                        onCfgChanged();
                    }
                });

        LinearLayout repeatRow = UiKit.hbox(this);
        repeatRow.addView(UiKit.text(this, "同一字符最多出现", 13, UiKit.TEXT_2),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        maxRepeatField = UiKit.numberEdit(this, 18, 52, UiKit.ACCENT);
        setFieldText(maxRepeatField, cfg.maxCharRepeat);
        repeatRow.addView(maxRepeatField, new LinearLayout.LayoutParams(d(52), WRAP));
        attachNumberWatcher(maxRepeatField, 0, MAX_LEN, new ValueSink() {
            @Override
            public void onValue(int value) {
                cfg.maxCharRepeat = value;
                onCfgChanged();
            }
        });
        TextView ci = UiKit.text(this, "次", 11, UiKit.MUTED);
        repeatRow.addView(ci, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(ci, d(2), 0, 0, 0);
        TextView zeroTip = UiKit.text(this, "0 = 不限", 10, UiKit.MUTED);
        repeatRow.addView(zeroTip, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(zeroTip, d(10), 0, 0, 0);
        body.addView(repeatRow, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(repeatRow, 0, d(12), 0, 0);

        addHairline(body, 16, 4);
        body.addView(UiKit.label(this, "自定义字符集"), new LinearLayout.LayoutParams(MATCH, WRAP));
        customUpperField = inputRow(body, "大写只允许这些字符",
                "例如 ABC，留空 = 默认 A-Z", cfg.customUpperChars);
        customLowerField = inputRow(body, "小写只允许这些字符",
                "例如 xyz，留空 = 默认 a-z", cfg.customLowerChars);
        customDigitField = inputRow(body, "数字只允许这些字符",
                "例如 02468，留空 = 默认 0-9", cfg.customDigitChars);
        attachInputWatcher(customUpperField);
        attachInputWatcher(customLowerField);
        attachInputWatcher(customDigitField);

        addHairline(body, 16, 4);
        body.addView(UiKit.label(this, "模式与工具"), new LinearLayout.LayoutParams(MATCH, WRAP));
        swLucky = switchRow(body, "吉祥 / 谐音数字模式",
                "520、1314、888 等随机拼接（强度低、易被猜到）", luckyMode,
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        if (syncing) {
                            return;
                        }
                        applyLuckyMode(checked);
                    }
                });

        swPhrase = switchRow(body, "密码短语模式", "用单词组成易记短语（忽略长度与字符组成）",
                cfg.passphrase, new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean checked) {
                        if (syncing) {
                            return;
                        }
                        applyPhraseMode(checked);
                    }
                });

        TextView presetLabel = UiKit.text(this, "预设方案", 13, UiKit.TEXT_2);
        body.addView(presetLabel, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(presetLabel, 0, d(12), 0, d(6));
        String[] presets = {"强密码", "易读", "纯数字", "长密码", "短语", "谐音"};
        LinearLayout presetRow1 = UiKit.hbox(this);
        LinearLayout presetRow2 = UiKit.hbox(this);
        for (int i = 0; i < presets.length; i++) {
            final int index = i;
            TextView chip = stateChip();
            chip.setText(presets[i]);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applyPreset(index);
                }
            });
            LinearLayout row = i < 3 ? presetRow1 : presetRow2;
            row.addView(chip, new LinearLayout.LayoutParams(WRAP, WRAP));
            if (i % 3 != 0) {
                UiKit.margins(chip, d(6), 0, 0, 0);
            }
        }
        body.addView(presetRow1, new LinearLayout.LayoutParams(MATCH, WRAP));
        body.addView(presetRow2, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(presetRow2, 0, d(8), 0, 0);

        LinearLayout histRow = UiKit.hbox(this);
        histRow.setPadding(d(2), d(16), d(2), d(16));
        histRow.setClickable(true);
        histRow.setFocusable(true);
        histRow.setBackground(UiKit.rippleRounded(UiKit.shape(0x00000000, 12, this), 12, this));
        historyLabel = UiKit.text(this, "生成历史 (0)", 14, UiKit.TEXT);
        histRow.addView(historyLabel, new LinearLayout.LayoutParams(0, WRAP, 1f));
        histRow.addView(UiKit.text(this, "›", 18, UiKit.MUTED),
                new LinearLayout.LayoutParams(WRAP, WRAP));
        histRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHistory();
            }
        });
        body.addView(histRow, new LinearLayout.LayoutParams(MATCH, WRAP));
    }

    private void applyDisplayChip(TextView chip, boolean selected) {
        if (chip == null) {
            return;
        }
        chip.setTextColor(selected ? UiKit.ON_ACCENT : UiKit.TEXT_2);
        chip.setBackground(UiKit.shape(selected ? UiKit.ACCENT : UiKit.SURFACE_2, 999, this));
    }

    private void toggleCompositionMode() {
        manualComposition = !manualComposition;
        if (!manualComposition && enabledTypeCount() >= 2) {
            randomizeComposition(compositionTarget());
            syncTypeRowStates();
            refreshRemaining();
            refreshPreview();
        } else {
            syncTypeRowStates();
        }
        savePrefs();
    }

    private void refreshLastTypeChips() {
        for (int i = 0; i < lastTypeChips.length; i++) {
            applyDisplayChip(lastTypeChips[i], (i - 1) == cfg.lastCharType);
        }
    }

    /** 同步所有控件到 cfg（预设/迁移后用）。 */
    private void syncAllUiFromCfg() {
        syncing = true;
        setSwitchSilently(swAmbiguous, cfg.excludeAmbiguous);
        setSwitchSilently(swAdjacent, cfg.noAdjacentRepeat);
        setSwitchSilently(swAnyRepeat, cfg.noAnyRepeat);
        setSwitchSilently(swFirstLetter, cfg.firstMustBeLetter);
        setSwitchSilently(swFirstLastDifferent, cfg.firstLastDifferent);
        setSwitchSilently(swPhrase, cfg.passphrase);
        setSwitchSilently(swLucky, luckyMode);
        setSwitchSilently(swPhraseCapitalize, cfg.phraseCapitalize);
        setSwitchSilently(swPhraseAddNumber, cfg.phraseAddNumber);
        setTextSilent(etExtra, cfg.extraChars);
        setTextSilent(etExclude, cfg.excludeChars);
        setTextSilent(etSymbols, cfg.customSymbols);
        setTextSilent(etRequired, cfg.requiredChars);
        if (maxRepeatField != null) {
            setFieldText(maxRepeatField, cfg.maxCharRepeat);
        }
        setTextSilent(customUpperField, cfg.customUpperChars);
        setTextSilent(customLowerField, cfg.customLowerChars);
        setTextSilent(customDigitField, cfg.customDigitChars);
        if (phraseWordsField != null) {
            setFieldText(phraseWordsField, cfg.phraseWords);
        }
        if (phraseWordsSeek != null) {
            phraseWordsSeek.setProgress(clamp(cfg.phraseWords, 2, 10) - 2);
        }
        syncing = false;
        syncTypeRowStates();
        updateLengthUiSilent();
        refreshRequiredEntriesUi();
        refreshLastTypeChips();
        refreshSeparatorChips();
        refreshLuckyChips();
        updatePhraseUi();
        refreshRemaining();
        refreshPreview();
    }

    private void setSwitchSilently(Switch sw, boolean checked) {
        if (sw != null) {
            sw.setChecked(checked);
        }
    }

    private void setTextSilent(EditText field, String text) {
        if (field != null) {
            field.setText(text == null ? "" : text);
        }
    }

    private void applyPreset(int index) {
        syncing = true;
        cfg.passphrase = false;
        luckyMode = false;
        cfg.phraseWords = 4;
        cfg.phraseSeparator = "-";
        cfg.phraseCapitalize = true;
        cfg.phraseAddNumber = false;
        cfg.lastCharType = -1;
        cfg.firstLastDifferent = false;
        cfg.maxCharRepeat = 0;
        cfg.noAdjacentRepeat = true;
        cfg.noAnyRepeat = false;
        cfg.firstMustBeLetter = false;
        cfg.requiredEntries = "";
        cfg.requiredChars = "";
        cfg.requiredEach = 1;
        cfg.extraChars = "";
        cfg.excludeChars = "";
        cfg.customSymbols = "";
        cfg.customUpperChars = "";
        cfg.customLowerChars = "";
        cfg.customDigitChars = "";
        cfg.excludeAmbiguous = false;
        switch (index) {
            case 0:
                cfg.length = 16;
                cfg.useUpper = true;
                cfg.useLower = true;
                cfg.useDigits = true;
                cfg.useSymbols = true;
                cfg.fixedUpper = 4;
                cfg.fixedLower = 4;
                cfg.fixedDigits = 4;
                cfg.fixedSymbols = 4;
                manualComposition = true;
                break;
            case 1:
                cfg.length = 12;
                cfg.useUpper = true;
                cfg.useLower = true;
                cfg.useDigits = true;
                cfg.useSymbols = false;
                cfg.excludeAmbiguous = true;
                cfg.fixedUpper = 4;
                cfg.fixedLower = 4;
                cfg.fixedDigits = 4;
                cfg.fixedSymbols = -1;
                manualComposition = true;
                break;
            case 2:
                cfg.length = 6;
                cfg.useUpper = false;
                cfg.useLower = false;
                cfg.useDigits = true;
                cfg.useSymbols = false;
                cfg.excludeAmbiguous = true;
                cfg.fixedUpper = -1;
                cfg.fixedLower = -1;
                cfg.fixedDigits = -1;
                cfg.fixedSymbols = -1;
                manualComposition = false;
                break;
            case 3:
                cfg.length = 24;
                cfg.useUpper = true;
                cfg.useLower = true;
                cfg.useDigits = true;
                cfg.useSymbols = true;
                cfg.fixedUpper = 6;
                cfg.fixedLower = 6;
                cfg.fixedDigits = 6;
                cfg.fixedSymbols = 6;
                manualComposition = true;
                break;
            case 4:
                cfg.passphrase = true;
                cfg.phraseWords = 4;
                cfg.phraseSeparator = "-";
                cfg.phraseCapitalize = true;
                cfg.phraseAddNumber = false;
                break;
            default:
                cfg.passphrase = false;
                luckyMode = true;
                luckyParts = 2;
                break;
        }
        syncing = false;
        syncAllUiFromCfg();
        savePrefs();
        generate();
    }

    private void recordHistory(List<String> list) {
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            String p = list.get(i);
            history.remove(p);
            history.add(0, p);
        }
        while (history.size() > 40) {
            history.remove(history.size() - 1);
        }
        if (historyLabel != null) {
            historyLabel.setText("生成历史 (" + history.size() + ")");
        }
    }

    private void showHistory() {
        if (rootContainer == null || historyOverlay != null) {
            return;
        }
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(UiKit.BG);
        overlay.setClickable(true);

        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        FrameLayout.LayoutParams pageLp = new FrameLayout.LayoutParams(MATCH, MATCH);
        pageLp.bottomMargin = d(96);
        overlay.addView(page, pageLp);
        LinearLayout content = UiKit.vbox(this);
        int hp = d(24);
        content.setPadding(hp, d(16), hp, d(16));
        page.addView(content, new ScrollView.LayoutParams(MATCH, WRAP));

        LinearLayout head = UiKit.hbox(this);
        TextView title = UiKit.text(this, "生成历史", 22, UiKit.TEXT);
        UiKit.medium(title);
        head.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView close = UiKit.iconButton(this, "✕");
        close.setTextSize(16);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeHistory();
            }
        });
        head.addView(close, new LinearLayout.LayoutParams(d(42), d(42)));
        content.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        if (history.isEmpty()) {
            TextView empty = UiKit.text(this, "还没有生成记录", 13, UiKit.MUTED);
            content.addView(empty, new LinearLayout.LayoutParams(MATCH, WRAP));
            UiKit.margins(empty, 0, d(16), 0, 0);
        } else {
            TextView tip = UiKit.text(this, "点按任意密码复制 · 只保存在本次运行内存中", 11, UiKit.MUTED);
            content.addView(tip, new LinearLayout.LayoutParams(MATCH, WRAP));
            UiKit.margins(tip, 0, d(4), 0, d(10));
            LinearLayout listBox = UiKit.vbox(this);
            for (int i = 0; i < history.size(); i++) {
                if (i > 0) {
                    addHairline(listBox, 0, 0);
                }
                final String pwd = history.get(i);
                LinearLayout row = UiKit.hbox(this);
                row.setPadding(d(2), d(12), d(2), d(12));
                row.setClickable(true);
                TextView pwdText = UiKit.text(this, pwd, 15, UiKit.TEXT);
                UiKit.mono(pwdText);
                row.addView(pwdText, new LinearLayout.LayoutParams(0, WRAP, 1f));
                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        copyToClipboard(pwd, "已复制");
                    }
                });
                listBox.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
            }
            content.addView(listBox, new LinearLayout.LayoutParams(MATCH, WRAP));
        }

        TextView clear = UiKit.text(this, "清空历史", 14, UiKit.TEXT);
        clear.setGravity(Gravity.CENTER);
        clear.setBackground(UiKit.rippleRounded(UiKit.shape(0x00000000, 16, 1, UiKit.HAIRLINE, this), 16, this));
        clear.setClickable(true);
        clear.setFocusable(true);
        FrameLayout.LayoutParams clearLp = new FrameLayout.LayoutParams(MATCH, d(52));
        clearLp.gravity = Gravity.BOTTOM;
        clearLp.leftMargin = d(24);
        clearLp.rightMargin = d(24);
        clearLp.bottomMargin = d(22);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                history.clear();
                if (historyLabel != null) {
                    historyLabel.setText("生成历史 (0)");
                }
                closeHistory();
                showHistory();
            }
        });
        overlay.addView(clear, clearLp);

        rootContainer.addView(overlay, new FrameLayout.LayoutParams(MATCH, MATCH));
        historyOverlay = overlay;
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(160).start();
    }

    private void closeHistory() {
        if (historyOverlay == null) {
            return;
        }
        final View overlay = historyOverlay;
        historyOverlay = null;
        overlay.animate().alpha(0f).setDuration(140).withEndAction(new Runnable() {
            @Override
            public void run() {
                ViewGroup parent = overlay.getParent() instanceof ViewGroup
                        ? (ViewGroup) overlay.getParent() : null;
                if (parent != null) {
                    parent.removeView(overlay);
                }
            }
        }).start();
    }

    private void buildFooter(LinearLayout parent) {
        TextView foot = UiKit.text(this,
                "密码只在本机内存中生成，不联网、不上传、不保存结果", 10, UiKit.MUTED);
        foot.setGravity(Gravity.CENTER);
        parent.addView(foot, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(foot, 0, d(26), 0, d(6));
    }

    private void makeSliderFriendly(SeekBar seek) {
        // 加大触摸区域 + 放大滑块；拖动时请求父容器不要拦截，避免 ScrollView 抢走手势。
        // 滑块半径 = 13dp：左右 padding 也设 13dp、thumbOffset 同样 13dp，
        // 这样滑到最小/最大时滑块刚好贴住边界，不会“滑出”控件外。
        int half = d(13);
        seek.setPadding(half, d(12), half, d(12));
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(UiKit.ACCENT);
        thumb.setSize(half * 2, half * 2);
        thumb.setStroke(d(3), UiKit.BG);
        seek.setThumb(thumb);
        seek.setThumbOffset(half);
        seek.setSplitTrack(false);
        seek.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                    case MotionEvent.ACTION_MOVE:
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(false);
                        }
                        break;
                    default:
                        break;
                }
                return false;
            }
        });
    }

    // ------------------------------------------------------------------ 小组件

    private void addHairline(LinearLayout parent, int topDp, int bottomDp) {
        View v = new View(this);
        v.setBackgroundColor(UiKit.HAIRLINE);
        parent.addView(v, new LinearLayout.LayoutParams(MATCH, Math.max(1, d(1))));
        UiKit.margins(v, 0, d(topDp), 0, d(bottomDp));
    }

    private Switch switchRow(LinearLayout parent, String title, String subtitle, boolean checked,
                             CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = UiKit.hbox(this);
        row.setPadding(0, d(10), 0, d(10));

        LinearLayout col = UiKit.vbox(this);
        col.addView(UiKit.text(this, title, 14, UiKit.TEXT), new LinearLayout.LayoutParams(MATCH, WRAP));
        TextView sub = UiKit.text(this, subtitle, 11, UiKit.MUTED);
        col.addView(sub, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(sub, 0, d(2), 0, 0);
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(checked);
        UiKit.tintSwitch(sw);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw, new LinearLayout.LayoutParams(WRAP, WRAP));
        UiKit.margins(sw, d(10), 0, 0, 0);
        parent.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        return sw;
    }

    private EditText inputRow(LinearLayout parent, String label, String hint, String value) {
        TextView lab = UiKit.text(this, label, 11, UiKit.TEXT_2);
        parent.addView(lab, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(lab, 0, d(12), 0, d(6));
        EditText e = UiKit.input(this, hint, value);
        parent.addView(e, new LinearLayout.LayoutParams(MATCH, WRAP));
        return e;
    }

    // ------------------------------------------------------------------ 数字输入

    private void setFieldText(EditText field, int value) {
        if (field == null) {
            return;
        }
        String text = String.valueOf(value);
        if (!text.equals(field.getText().toString())) {
            field.setText(text);
            field.setSelection(text.length());
        }
    }

    private void setFieldTextSilent(EditText field, int value) {
        syncing = true;
        setFieldText(field, value);
        syncing = false;
    }

    private void attachNumberWatcher(final EditText field, final int min, final int max,
                                     final ValueSink sink) {
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (syncing) {
                    return;
                }
                int value = parseInt(s.toString(), Integer.MIN_VALUE);
                if (value > max) {
                    setFieldTextSilent(field, max);
                    sink.onValue(max);
                } else if (value >= min) {
                    sink.onValue(value);
                }
            }
        });
        field.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) {
                    int value = clamp(parseInt(field.getText().toString(), min), min, max);
                    setFieldTextSilent(field, value);
                    sink.onValue(value);
                }
            }
        });
    }

    private void attachInputWatcher(EditText field) {
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (syncing) {
                    return;
                }
                syncInputs();
                refreshPreview();
            }
        });
    }

    private static int parseInt(String text, int fallback) {
        if (text == null || text.length() == 0) {
            return fallback;
        }
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void applyLength(int value) {
        cfg.length = clamp(value, minLengthWithReserved(), MAX_LEN);
        if (enabledTypeCount() >= 2) {
            int target = compositionTarget();
            if (manualComposition) {
                // 手动调过数量：按当前比例缩放，尽量保留手动配比
                distributeToSum(target);
            } else {
                // 没手动固定：拖动长度时随机重排各类数量（每类 ≥1）
                randomizeComposition(target);
            }
        }
        syncing = true;
        if (lengthSeek != null) {
            lengthSeek.setProgress(cfg.length - MIN_LEN);
        }
        setFieldText(lengthField, cfg.length);
        syncing = false;
        syncTypeRowStates();
        refreshRemaining();
        refreshPreview();
        savePrefs();
    }

    private void applyCount(int value) {
        cfg.count = clamp(value, MIN_COUNT, MAX_COUNT);
        syncing = true;
        if (countSeek != null) {
            countSeek.setProgress(cfg.count - MIN_COUNT);
        }
        setFieldText(countField, cfg.count);
        syncing = false;
        refreshPreview();
        savePrefs();
    }

    private void applyFixed(int idx, int value) {
        if (syncing || enabledTypeCount() < 2) {
            return;
        }
        manualComposition = true;
        setFixed(idx, clamp(value, 1, MAX_LEN));
        cfg.length = clamp(fixedSum() + requiredReservedSlots(),
                minLengthWithReserved(), MAX_LEN);
        ensureCompositionConsistent();
        updateLengthUiSilent();
        syncTypeRowStates();
        refreshRemaining();
        refreshPreview();
        savePrefs();
    }

    private boolean lastTypeAvailable() {
        if (cfg.lastCharType < 0) {
            return true;
        }
        if (cfg.lastCharType == 2) {
            return cfg.useSymbols;
        }
        if (cfg.lastCharType == 1) {
            return cfg.useDigits;
        }
        return cfg.useUpper || cfg.useLower;
    }

    /** 必含字符占用的固定位数（每条 entries 次数 + requiredChars × requiredEach）。 */
    private int requiredReservedSlots() {
        int reserved = cfg.requiredChars.length() * Math.max(1, cfg.requiredEach);
        LinkedHashMap<Character, Integer> map = parseRequiredEntries(cfg.requiredEntries);
        for (Integer value : map.values()) {
            reserved += value.intValue();
        }
        return reserved;
    }

    private int minLengthWithReserved() {
        return minLengthAllowed() + requiredReservedSlots();
    }

    private int compositionTarget() {
        return clamp(cfg.length - requiredReservedSlots(), minLengthAllowed(), MAX_LEN);
    }

    private int minLengthAllowed() {
        return Math.max(MIN_LEN, enabledTypeCount());
    }

    private int enabledTypeCount() {
        int n = 0;
        for (int i = 0; i < 4; i++) {
            if (isTypeOn(i)) {
                n++;
            }
        }
        return n;
    }

    private int firstEnabledType() {
        for (int i = 0; i < 4; i++) {
            if (isTypeOn(i)) {
                return i;
            }
        }
        return 2;
    }

    private void updateLengthUiSilent() {
        syncing = true;
        if (lengthSeek != null) {
            lengthSeek.setProgress(cfg.length - MIN_LEN);
        }
        setFieldText(lengthField, cfg.length);
        syncing = false;
    }

    /** 把各类数量按比例分到总长 target 上，保证和恰好等于 target。 */
    /** 随机把 target 份分给各类：每类先 1 个，剩余随机分配（因此每类最大值自然 ≤ target-1）。 */
    private void randomizeComposition(int target) {
        int n = enabledTypeCount();
        if (n < 2) {
            return;
        }
        target = clamp(target, minLengthAllowed(), MAX_LEN);
        int[] out = new int[n];
        for (int i = 0; i < n; i++) {
            out[i] = 1;
        }
        int extra = target - n;
        for (int k = 0; k < extra; k++) {
            out[uiRandom.nextInt(n)]++;
        }
        int k = 0;
        for (int i = 0; i < 4; i++) {
            if (isTypeOn(i)) {
                setFixed(i, out[k]);
                k++;
            }
        }
    }

    private void distributeToSum(int target) {
        int n = enabledTypeCount();
        if (n == 0) {
            return;
        }
        int[] values = new int[n];
        int k = 0;
        for (int i = 0; i < 4; i++) {
            if (isTypeOn(i)) {
                values[k] = Math.max(0, fixedOf(i));
                k++;
            }
        }
        target = clamp(target, minLengthAllowed(), MAX_LEN);
        int extra = target - n; // 每类先保留 1 个
        int[] weights = new int[n];
        int wsum = 0;
        for (int i = 0; i < n; i++) {
            weights[i] = Math.max(0, values[i] - 1);
            wsum += weights[i];
        }
        int[] out = new int[n];
        if (wsum <= 0) {
            int base = extra / n;
            int rem = extra % n;
            for (int i = 0; i < n; i++) {
                out[i] = 1 + base + (i < rem ? 1 : 0);
            }
        } else {
            int assigned = 0;
            for (int i = 0; i < n; i++) {
                out[i] = 1 + (int) Math.round(weights[i] * (double) extra / wsum);
                assigned += out[i];
            }
            int diff = target - assigned;
            while (diff != 0) {
                int j = 0;
                for (int i = 1; i < n; i++) {
                    if (out[i] > out[j]) {
                        j = i;
                    }
                }
                if (diff > 0) {
                    out[j]++;
                    diff--;
                } else if (out[j] > 1) {
                    out[j]--;
                    diff++;
                } else {
                    int p = -1;
                    for (int i = 0; i < n; i++) {
                        if (out[i] > 1) {
                            p = i;
                            break;
                        }
                    }
                    if (p < 0) {
                        break;
                    }
                    out[p]--;
                    diff++;
                }
            }
        }
        k = 0;
        for (int i = 0; i < 4; i++) {
            if (isTypeOn(i)) {
                setFixed(i, out[k]);
                k++;
            }
        }
    }

    private void adjustSumTo(int target) {
        target = clamp(target, minLengthAllowed(), MAX_LEN);
        int n = enabledTypeCount();
        if (n == 0) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            if (isTypeOn(i) && fixedOf(i) < 1) {
                setFixed(i, 1);
            }
        }
        if (fixedSum() == target) {
            return;
        }
        if (fixedSum() < target) {
            int add = target - fixedSum();
            for (int i = 0; i < 4 && add > 0; i++) {
                if (isTypeOn(i)) {
                    setFixed(i, fixedOf(i) + add);
                    add = 0;
                }
            }
            if (fixedSum() != target) {
                distributeToSum(target);
            }
        } else {
            while (fixedSum() > target) {
                int j = -1;
                int best = 1;
                for (int i = 0; i < 4; i++) {
                    if (isTypeOn(i) && fixedOf(i) > best) {
                        best = fixedOf(i);
                        j = i;
                    }
                }
                if (j < 0) {
                    break;
                }
                setFixed(j, fixedOf(j) - 1);
            }
            if (fixedSum() != target) {
                distributeToSum(target);
            }
        }
    }

    /** 数量与长度保持一致：每类至少 1、总和等于密码长度（2 类及以上时生效）。 */
    private void ensureCompositionConsistent() {
        int n = enabledTypeCount();
        if (n < 2) {
            return;
        }
        int reserved = requiredReservedSlots();
        int minLength = minLengthAllowed() + reserved;
        if (cfg.length < minLength) {
            cfg.length = Math.min(MAX_LEN, minLength);
            updateLengthUiSilent();
        }
        int target = clamp(cfg.length - reserved, minLengthAllowed(), MAX_LEN);
        if (cfg.length - reserved != target) {
            cfg.length = Math.min(MAX_LEN, target + reserved);
            updateLengthUiSilent();
        }
        boolean need = fixedSum() != target;
        if (!need) {
            for (int i = 0; i < 4; i++) {
                if (isTypeOn(i) && fixedOf(i) < 1) {
                    need = true;
                    break;
                }
            }
        }
        if (need) {
            distributeToSum(target);
        }
    }

    // ------------------------------------------------------------------ 类型状态

    private boolean isTypeOn(int idx) {
        switch (idx) {
            case 0:
                return cfg.useUpper;
            case 1:
                return cfg.useLower;
            case 2:
                return cfg.useDigits;
            default:
                return cfg.useSymbols;
        }
    }

    private void setTypeOn(int idx, boolean on) {
        switch (idx) {
            case 0:
                cfg.useUpper = on;
                break;
            case 1:
                cfg.useLower = on;
                break;
            case 2:
                cfg.useDigits = on;
                break;
            default:
                cfg.useSymbols = on;
                break;
        }
    }

    private int fixedOf(int idx) {
        switch (idx) {
            case 0:
                return cfg.fixedUpper;
            case 1:
                return cfg.fixedLower;
            case 2:
                return cfg.fixedDigits;
            default:
                return cfg.fixedSymbols;
        }
    }

    private void setFixed(int idx, int value) {
        switch (idx) {
            case 0:
                cfg.fixedUpper = value;
                break;
            case 1:
                cfg.fixedLower = value;
                break;
            case 2:
                cfg.fixedDigits = value;
                break;
            default:
                cfg.fixedSymbols = value;
                break;
        }
    }

    private int typeColor(int idx) {
        switch (idx) {
            case 0:
                return UiKit.TYPE_UPPER;
            case 1:
                return UiKit.TYPE_LOWER;
            case 2:
                return UiKit.TYPE_DIGITS;
            default:
                return UiKit.TYPE_SYMBOLS;
        }
    }

    private void setTypeEnabled(int idx, boolean enabled) {
        if (isTypeOn(idx) == enabled) {
            return;
        }
        if (!enabled && enabledTypeCount() == 1) {
            toast("至少保留一类字符");
            syncTypeRowStates();
            return;
        }
        setTypeOn(idx, enabled);
        if (!enabled) {
            lastFixed[idx] = Math.max(0, fixedOf(idx));
            setFixed(idx, -1);
        }
        if (!lastTypeAvailable()) {
            cfg.lastCharType = -1;
            refreshLastTypeChips();
        }
        if (enabledTypeCount() >= 2) {
            // 恢复上次记住的数量（没有就 1），再把总和调到当前长度
            for (int i = 0; i < 4; i++) {
                if (isTypeOn(i) && fixedOf(i) < 1) {
                    setFixed(i, lastFixed[i] > 0 ? lastFixed[i] : 1);
                }
            }
            int minLength = minLengthAllowed() + requiredReservedSlots();
            if (cfg.length < minLength) {
                cfg.length = Math.min(MAX_LEN, minLength);
            }
            ensureCompositionConsistent();
            updateLengthUiSilent();
        } else {
            // 只剩 0 或 1 类：记住数量后隐藏，密码全部来自这一类
            for (int i = 0; i < 4; i++) {
                if (isTypeOn(i)) {
                    lastFixed[i] = Math.max(1, fixedOf(i));
                }
            }
            cfg.fixedUpper = -1;
            cfg.fixedLower = -1;
            cfg.fixedDigits = -1;
            cfg.fixedSymbols = -1;
        }
        syncTypeRowStates();
        refreshRemaining();
        refreshPreview();
        savePrefs();
    }

    private void syncTypeRowStates() {
        boolean showCounts = uiMode >= 1 && enabledTypeCount() >= 2;
        syncing = true;
        for (int i = 0; i < 4; i++) {
            boolean on = isTypeOn(i);
            EditText field = typeFields[i];
            if (field != null) {
                setFieldText(field, on ? Math.max(1, fixedOf(i)) : 0);
                field.setEnabled(on);
                field.setTextColor(on ? UiKit.TEXT : UiKit.MUTED);
                field.setAlpha(on ? 1f : 0.35f);
                field.setVisibility(showCounts && on ? View.VISIBLE : View.GONE);
            }
            if (typeUnits[i] != null) {
                typeUnits[i].setVisibility(showCounts && on ? View.VISIBLE : View.GONE);
            }
            if (typeRows[i] != null) {
                typeRows[i].setAlpha(on ? 1f : 0.55f);
            }
            if (typeSwitches[i] != null) {
                typeSwitches[i].setChecked(on);
            }
        }
        if (manualChip != null) {
            manualChip.setVisibility(showCounts ? View.VISIBLE : View.GONE);
            manualChip.setText(manualComposition ? "数量 手动" : "数量 自动");
            applyDisplayChip(manualChip, manualComposition);
        }
        syncing = false;
    }

    private void refreshRemaining() {
        if (remainingHint == null) {
            return;
        }
        if (cfg.passphrase || luckyMode) {
            remainingHint.setText("");
            return;
        }
        int enabled = enabledTypeCount();
        if (enabled <= 1) {
            if (enabled == 1) {
                remainingHint.setText("全部为" + TYPE_NAMES[firstEnabledType()]);
            } else {
                remainingHint.setText("");
            }
            remainingHint.setTextColor(UiKit.MUTED);
            return;
        }
        int reserved = requiredReservedSlots();
        if (reserved > 0) {
            remainingHint.setText("必含 " + reserved + " 位 · 其余随机");
            if (typesTip != null) {
                typesTip.setText("数量合计 = 密码长度 − 必含 " + reserved + " 位");
            }
        } else {
            remainingHint.setText("按数量精确生成");
            if (typesTip != null) {
                typesTip.setText("每类至少 1 个，数量合计 = 密码长度");
            }
        }
        remainingHint.setTextColor(UiKit.TEXT_2);
    }

    private void applyAdvancedState() {
        if (advancedBody != null) {
            advancedBody.setVisibility(advancedOpen ? View.VISIBLE : View.GONE);
        }
        if (advancedArrow != null) {
            advancedArrow.setText(advancedOpen ? "⌃" : "⌄");
        }
    }

    // ------------------------------------------------------------------ 状态刷新

    private void onCfgChanged() {
        refreshPreview();
        savePrefs();
    }

    /**
     * 估算当前规则下有多少种不同组合（忽略固定配比等细约束，仅用于提示）：
     * 组合充足时隐藏提示；不足时提示组间重复已被自动规避/可能不足。
     */
    private void refreshComboHint() {
        if (comboHint == null) {
            return;
        }
        if (cfg.passphrase) {
            comboHint.setText("");
            return;
        }
        int pool = 0;
        try {
            pool = PasswordCore.poolSize(cfg);
        } catch (Throwable ignored) {
        }
        if (pool <= 0 || cfg.length <= 0) {
            comboHint.setText("");
            return;
        }
        double log10 = 0;
        if (cfg.noAnyRepeat) {
            if (cfg.length > pool) {
                comboHint.setText("「整串字符不重复」需要长度不超过可用字符数");
                comboHint.setTextColor(UiKit.DANGER);
                return;
            }
            for (int i = 0; i < cfg.length; i++) {
                log10 += Math.log10(pool - i);
            }
        } else {
            log10 = cfg.length * Math.log10(pool);
        }
        if (log10 > 6) {
            comboHint.setText("");
            return;
        }
        long combos = (long) Math.round(Math.pow(10, log10));
        if (combos < 1) {
            combos = 1;
        }
        if (combos < cfg.count) {
            comboHint.setText("当前规则约 " + combos + " 种组合，少于 " + cfg.count + " 组，只会生成不重复的部分");
            comboHint.setTextColor(UiKit.DANGER);
        } else {
            comboHint.setText("当前规则约 " + combos + " 种组合，组间已自动避免重复");
            comboHint.setTextColor(UiKit.MUTED);
        }
    }

    private void refreshPreview() {
        refreshComboHint();
        if (strengthText == null || strengthBar == null) {
            return;
        }
        if (luckyMode) {
            strengthText.setText("很弱 · 吉祥数字");
            strengthText.setTextColor(UiKit.DANGER);
            strengthBar.setLevel(1, UiKit.DANGER);
            return;
        }
        String err = PasswordCore.validate(cfg);
        if (err != null) {
            strengthText.setText("配置待调整");
            strengthText.setTextColor(UiKit.MUTED);
            strengthBar.setLevel(0, UiKit.MUTED);
            return;
        }
        double bits = PasswordCore.entropyBits(cfg);
        String label = PasswordCore.strengthLabel(bits);
        int color = colorForLabel(label);
        strengthText.setText(String.format(Locale.US, "%s · %.0f bit", label, bits));
        strengthText.setTextColor(color);
        strengthBar.setLevel(levelForLabel(label), color);
    }

    private static int colorForLabel(String label) {
        if (label == null) {
            return UiKit.MUTED;
        }
        if ("很弱".equals(label)) {
            return UiKit.DANGER;
        }
        if ("弱".equals(label)) {
            return UiKit.ORANGE;
        }
        if ("中等".equals(label)) {
            return UiKit.WARN;
        }
        return UiKit.ACCENT;
    }

    private static int levelForLabel(String label) {
        if (label == null) {
            return 0;
        }
        if ("很弱".equals(label)) {
            return 1;
        }
        if ("弱".equals(label)) {
            return 2;
        }
        if ("中等".equals(label)) {
            return 3;
        }
        return 4;
    }

    // ------------------------------------------------------------------ 生成与结果

    private void generate() {
        syncInputs();
        if (luckyMode) {
            generateLucky();
            savePrefs();
            return;
        }
        refreshRemaining();
        refreshPreview();
        String err = PasswordCore.validate(cfg);
        if (err != null) {
            toast(err);
            showIssue(err);
            return;
        }
        try {
            List<String> list = PasswordCore.generateUnique(cfg);
            results.clear();
            if (list != null) {
                results.addAll(list);
            }
            render();
            recordHistory(list);
            jumpToResults();
            if (list != null && list.size() < cfg.count) {
                toast("可用组合不足，仅生成 " + list.size() + " 组不重复密码");
            }
            savePrefs();
        } catch (RuntimeException e) {
            toast(e.getMessage() == null ? "生成失败，请放宽条件" : e.getMessage());
        }
    }

    private void showIssue(String message) {
        results.clear();
        if (resultList != null) {
            resultList.removeAllViews();
            TextView issue = UiKit.text(this, message, 13, UiKit.DANGER);
            issue.setPadding(0, d(14), 0, d(14));
            resultList.addView(issue, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        if (metaText != null) {
            metaText.setText("请调整上方设置后重新生成");
        }
        if (copyAllButton != null) {
            copyAllButton.setVisibility(View.INVISIBLE);
        }
        if (strengthText != null) {
            strengthText.setText("配置待调整");
            strengthText.setTextColor(UiKit.MUTED);
        }
        if (strengthBar != null) {
            strengthBar.setLevel(0, UiKit.MUTED);
        }
    }

    private void generateLucky() {
        results.clear();
        LinkedHashSet<String> used = new LinkedHashSet<String>();
        int attempts = 0;
        int limit = Math.max(400, cfg.count * 80);
        while (results.size() < cfg.count && attempts < limit) {
            attempts++;
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < Math.max(1, Math.min(3, luckyParts)); k++) {
                sb.append(LUCKY_FRAGMENTS[uiRandom.nextInt(LUCKY_FRAGMENTS.length)]);
            }
            String value = sb.toString();
            if (used.add(value)) {
                results.add(value);
            }
        }
        render();
        recordHistory(results);
        jumpToResults();
        if (results.size() < cfg.count) {
            toast("可用组合不足，仅生成 " + results.size() + " 组不重复密码");
        }
    }

    private void jumpToResults() {
        if (scrollView != null) {
            scrollView.post(new Runnable() {
                @Override
                public void run() {
                    scrollView.smoothScrollTo(0, 0);
                }
            });
        }
        if (resultBlock != null) {
            resultBlock.setAlpha(0.3f);
            resultBlock.animate().alpha(1f).setDuration(280).start();
        }
    }

    private void render() {
        resultList.removeAllViews();
        boolean hasResults = !results.isEmpty();
        copyAllButton.setVisibility(hasResults ? View.VISIBLE : View.INVISIBLE);
        if (!hasResults) {
            TextView empty = UiKit.text(this, "点击底部「生成密码」开始", 14, UiKit.MUTED);
            empty.setPadding(0, d(14), 0, d(14));
            resultList.addView(empty, new LinearLayout.LayoutParams(MATCH, WRAP));
            metaText.setText("");
            return;
        }

        if (results.size() == 1) {
            float singleSize = currentBaseSize();
            resultList.addView(passwordRow(results.get(0), singleSize),
                    new LinearLayout.LayoutParams(MATCH, WRAP));
            TextView tapHint = UiKit.text(this, "点按密码复制", 11, UiKit.MUTED);
            resultList.addView(tapHint, new LinearLayout.LayoutParams(MATCH, WRAP));
            UiKit.margins(tapHint, d(2), d(8), 0, 0);
        } else {
            renderMultiResults();
        }

        int pool = 0;
        try {
            pool = PasswordCore.poolSize(cfg);
        } catch (RuntimeException ignored) {
        }
        String meta;
        if (luckyMode) {
            meta = "吉祥数字 · " + results.size() + " 组";
        } else if (cfg.passphrase) {
            meta = cfg.phraseWords + " 词短语 · " + results.size() + " 组";
        } else {
            meta = cfg.length + " 位 · " + results.size() + " 组 · 池 " + pool;
        }
        if (results.size() < cfg.count) {
            meta += " · 组合不足";
        }
        metaText.setText(meta);

        // 结果列表完成动画的起点
        resultList.setAlpha(0f);
        resultList.animate().alpha(1f).setDuration(200).start();
    }

    private int maxResultLen() {
        int maxLen = 0;
        for (int i = 0; i < results.size(); i++) {
            maxLen = Math.max(maxLen, results.get(i).length());
        }
        return maxLen;
    }

    private int contentWidthDp() {
        float dp = getResources().getDisplayMetrics().density;
        return Math.round((getResources().getDisplayMetrics().widthPixels - d(52)) / dp);
    }

    /** 按当前字号/每排设置计算实际能放下的列数（密码太长时自动减列，避免文字被截断）。 */
    private int fitColumns(int requested, float textSize, int availableDp, int maxLen) {
        int cols = Math.max(1, Math.min(3, requested));
        float charWidth = textSize * 0.62f;
        while (cols > 1) {
            float cell = (availableDp - 16f) / cols;
            if (maxLen * charWidth + 10 <= cell) {
                return cols;
            }
            cols--;
        }
        return 1;
    }

    /** 自动字号：按组数连续微调（组越少字越大）；用户自定义时直接用自定义值。 */
    private float currentBaseSize() {
        if (fontSize > 0) {
            return fontSize;
        }
        int n = results.size();
        if (n <= 1) {
            return 34f;
        }
        return Math.max(18f, 32f - (n - 2) * 0.8f);
    }

    /**
     * 自适应列数：
     * - 字号较小（≤16sp）时，≥9 组且放得下就能三列；
     * - 普通/大字号时，≥18 组且放得下才三列；
     * - ≥8 组且放得下→两列；其余单列。
     */
    private int autoColumns(int availableDp, int maxLen) {
        int n = results.size();
        float base = currentBaseSize();
        int threeFrom = base <= 16.5f ? 9 : 18;
        if (n >= threeFrom) {
            int three = fitColumns(3, base, availableDp, maxLen);
            if (three >= 3) {
                return 3;
            }
        }
        if (n >= 8) {
            int two = fitColumns(2, base, availableDp, maxLen);
            if (two >= 2) {
                return 2;
            }
        }
        return 1;
    }

    private void renderMultiResults() {
        int maxLen = maxResultLen();
        float textSize = currentBaseSize();

        if (scrollDir == 1) {
            renderHorizontal(maxLen, textSize);
            return;
        }

        int columns = autoColumns(contentWidthDp(), maxLen);
        LinearLayout listBox = UiKit.vbox(this);
        addResultRows(listBox, columns, textSize, results.size(), 0);
        resultList.addView(listBox, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView hint = UiKit.text(this,
                "共 " + results.size() + " 组 · 点按任意密码复制", 11, UiKit.MUTED);
        resultList.addView(hint, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(hint, d(2), d(10), 0, 0);
    }

    /** 左右滑动：每组结果分页放进横向卡片，横向滑动翻页，页面仍只有一个纵向滚动条。 */
    private void renderHorizontal(int maxLen, float textSize) {
        int availDp = Math.max(220, contentWidthDp() - 26);
        int columns = autoColumns(availDp - 20, maxLen);
        int perPage = pageSize > 0 ? pageSize : columns * 6;
        int pages = (results.size() + perPage - 1) / perPage;
        float dp = getResources().getDisplayMetrics().density;
        int cardWidthPx = (int) (availDp * dp);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);
        LinearLayout strip = UiKit.hbox(this);
        strip.setPadding(0, 0, d(2), 0);
        hsv.addView(strip, new FrameLayout.LayoutParams(WRAP, WRAP));

        for (int p = 0; p < pages; p++) {
            int start = p * perPage;
            int end = Math.min(results.size(), start + perPage);
            LinearLayout card = UiKit.vbox(this);
            card.setBackground(UiKit.shape(UiKit.SURFACE_2, 16, this));
            card.setPadding(d(10), d(10), d(10), d(8));
            addResultRows(card, columns, textSize, end - start, start);
            TextView pageLabel = UiKit.text(this, (p + 1) + " / " + pages, 10, UiKit.MUTED);
            card.addView(pageLabel, new LinearLayout.LayoutParams(MATCH, WRAP));
            UiKit.margins(pageLabel, 0, d(8), 0, 0);
            strip.addView(card, new LinearLayout.LayoutParams(cardWidthPx, WRAP));
            UiKit.margins(card, 0, 0, d(10), 0);
        }
        resultList.addView(hsv, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView hint = UiKit.text(this,
                "左右滑动翻页 · 共 " + results.size() + " 组 · 点按任意密码复制", 11, UiKit.MUTED);
        resultList.addView(hint, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(hint, d(2), d(10), 0, 0);
    }

    private void addResultRows(LinearLayout box, int columns, float textSize, int total, int startIndex) {
        int rows = (total + columns - 1) / columns;
        for (int r = 0; r < rows; r++) {
            if (r > 0) {
                addHairline(box, 0, 0);
            }
            if (columns == 1) {
                box.addView(passwordRow(results.get(startIndex + r), textSize),
                        new LinearLayout.LayoutParams(MATCH, WRAP));
            } else {
                LinearLayout rowBox = UiKit.hbox(this);
                for (int c = 0; c < columns; c++) {
                    int local = r * columns + c;
                    if (local < total) {
                        rowBox.addView(gridCell(results.get(startIndex + local), textSize),
                                new LinearLayout.LayoutParams(0, WRAP, 1f));
                    } else {
                        rowBox.addView(new View(this),
                                new LinearLayout.LayoutParams(0, WRAP, 1f));
                    }
                }
                box.addView(rowBox, new LinearLayout.LayoutParams(MATCH, WRAP));
            }
        }
    }

    private View gridCell(final String password, float sizeSp) {
        TextView cell = UiKit.text(this, password, sizeSp, UiKit.TEXT);
        UiKit.mono(cell);
        cell.setSingleLine(true);
        cell.setPadding(d(2), d(13), d(2), d(13));
        cell.setClickable(true);
        cell.setFocusable(true);
        cell.setBackground(UiKit.rippleRounded(UiKit.shape(0x00000000, 10, this), 10, this));
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                copyToClipboard(password, "已复制");
            }
        });
        return cell;
    }

    private View passwordRow(final String password, float sizeSp) {
        boolean big = sizeSp >= 24f;
        LinearLayout row = UiKit.hbox(this);
        row.setPadding(d(2), big ? d(15) : d(12), d(2), big ? d(15) : d(12));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(UiKit.rippleRounded(UiKit.shape(0x00000000, 12, this), 12, this));

        TextView pwd = UiKit.text(this, password, sizeSp, UiKit.TEXT);
        UiKit.mono(pwd);
        if (big) {
            pwd.setLetterSpacing(0.02f);
        }
        row.addView(pwd, new LinearLayout.LayoutParams(0, WRAP, 1f));

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                copyToClipboard(password, "已复制");
            }
        });
        return row;
    }

    private TextView stateChip() {
        TextView chip = UiKit.text(this, "", 11, UiKit.TEXT_2);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(d(12), d(6), d(12), d(6));
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setBackground(UiKit.rippleRounded(UiKit.shape(UiKit.SURFACE_2, 999, this), 999, this));
        return chip;
    }

    private void refreshDisplayChips() {
        if (sizeChip != null) {
            sizeChip.setText(fontSize > 0 ? ("字号 " + fontSize) : "字号 自动");
        }
        if (dirChip != null) {
            dirChip.setText(scrollDir == 0 ? "上下 ↕" : "左右 ↔");
        }
        if (pageChip != null) {
            boolean horizontal = scrollDir == 1;
            pageChip.setVisibility(horizontal ? View.VISIBLE : View.GONE);
            pageChip.setText(pageSize > 0 ? ("每页 " + pageSize) : "每页 自动");
        }
    }

    private void cyclePageSize() {
        // 每页组数只允许偶数：自动 → 6 → 8 → 10 → 12 → 14 → 自动
        if (pageSize == 0) {
            pageSize = 6;
        } else if (pageSize == 6) {
            pageSize = 8;
        } else if (pageSize == 8) {
            pageSize = 10;
        } else if (pageSize == 10) {
            pageSize = 12;
        } else if (pageSize == 12) {
            pageSize = 14;
        } else {
            pageSize = 0;
        }
        refreshDisplayChips();
        render();
        savePrefs();
    }

    /** 点一下切换：上下 ↕ ↔ 左右 */
    private void toggleScrollDir() {
        scrollDir = 1 - scrollDir;
        refreshDisplayChips();
        render();
        savePrefs();
    }

    private void showFontDialog() {
        LinearLayout panel = UiKit.vbox(this);
        panel.setPadding(d(24), d(6), d(24), d(0));

        final TextView auto = UiKit.text(this, "", 12, UiKit.ACCENT);
        auto.setPadding(d(4), d(10), d(4), d(10));
        auto.setClickable(true);

        LinearLayout valueRow = UiKit.hbox(this);
        valueRow.addView(UiKit.text(this, "字号", 12, UiKit.TEXT_2),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        final TextView value = UiKit.text(this, "", 13, UiKit.ACCENT);
        valueRow.addView(value, new LinearLayout.LayoutParams(WRAP, WRAP));

        final SeekBar seek = new SeekBar(this);
        seek.setMax(36 - 12);
        UiKit.tintSeekBar(seek);
        seek.setPadding(d(2), d(8), d(2), d(8));

        final boolean[] updating = {false};
        updateFontPanel(auto, value, seek, updating);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || updating[0]) {
                    return;
                }
                fontSize = 12 + progress;
                updateFontPanel(auto, value, seek, updating);
                render();
                savePrefs();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        auto.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fontSize = 0;
                updateFontPanel(auto, value, seek, updating);
                render();
                savePrefs();
            }
        });

        panel.addView(auto, new LinearLayout.LayoutParams(MATCH, WRAP));
        panel.addView(valueRow, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(valueRow, 0, d(12), 0, 0);
        panel.addView(seek, new LinearLayout.LayoutParams(MATCH, WRAP));
        new AlertDialog.Builder(this)
                .setTitle("结果字号")
                .setView(panel)
                .setPositiveButton("完成", null)
                .show();
    }

    private void updateFontPanel(TextView auto, TextView value, SeekBar seek, boolean[] updating) {
        boolean isAuto = fontSize == 0;
        auto.setText(isAuto ? "✓ 自动（随组数微调）" : "自动（随组数微调）");
        auto.setTextColor(isAuto ? UiKit.ACCENT : UiKit.TEXT_2);
        int shown = isAuto ? Math.round(currentBaseSize()) : fontSize;
        value.setText(isAuto ? ("自动 · " + shown + "sp") : (shown + "sp"));
        updating[0] = true;
        seek.setProgress(clamp(shown, 12, 36) - 12);
        updating[0] = false;
    }

    private void copyAll() {
        if (results.isEmpty()) {
            toast("还没有可复制的密码");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < results.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(results.get(i));
        }
        copyToClipboard(sb.toString(), "已复制 " + results.size() + " 组密码");
    }

    private void copyToClipboard(String text, String msg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("密码", text));
        }
        toast(msg);
    }

    private void toast(String msg) {
        if (msg != null && msg.length() > 0) {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------ 持久化

    private void loadPrefs() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        Config defaults = new Config();
        cfg.length = clamp(sp.getInt("len", 16), MIN_LEN, MAX_LEN);
        cfg.count = clamp(sp.getInt("count", 8), MIN_COUNT, MAX_COUNT);
        cfg.useUpper = sp.getBoolean("upper", defaults.useUpper);
        cfg.useLower = sp.getBoolean("lower", defaults.useLower);
        cfg.useDigits = sp.getBoolean("digits", defaults.useDigits);
        cfg.useSymbols = sp.getBoolean("symbolsOn", defaults.useSymbols);
        cfg.customSymbols = sp.getString("symbolChars", "");
        cfg.extraChars = sp.getString("extra", "");
        cfg.excludeChars = sp.getString("exclude", "");
        cfg.excludeAmbiguous = sp.getBoolean("ambiguous", false);
        cfg.noAdjacentRepeat = sp.getBoolean("adjacent", defaults.noAdjacentRepeat);
        cfg.noAnyRepeat = sp.getBoolean("anyRepeat", false);
        cfg.firstMustBeLetter = sp.getBoolean("firstLetter", false);
        cfg.requiredChars = sp.getString("required", "");
        cfg.requiredEach = clamp(sp.getInt("reqEach", 1), 1, 10);
        cfg.requiredEntries = sp.getString("requiredEntries", "");
        fontSize = clamp(sp.getInt("fontSize", 0), 0, 36);
        if (fontSize > 0 && fontSize < 12) {
            fontSize = 12;
        }
        pageSize = clamp(sp.getInt("pageSize", 0), 0, 14);
        if (pageSize != 0 && pageSize != 6 && pageSize != 8 && pageSize != 10
                && pageSize != 12 && pageSize != 14) {
            // 兼容旧版奇数配置：就近取偶数，取不到就回自动
            pageSize = (pageSize % 2 == 0) ? pageSize : pageSize - 1;
            if (pageSize != 6 && pageSize != 8 && pageSize != 10 && pageSize != 12 && pageSize != 14) {
                pageSize = 0;
            }
        }
        scrollDir = clamp(sp.getInt("scrollDir", 0), 0, 1);
        manualComposition = sp.getBoolean("compositionManual", false);
        uiMode = clamp(sp.getInt("uiMode", 1), 0, 2);
        if (cfg.requiredEntries.length() == 0 && cfg.requiredChars.length() > 0) {
            // v2 迁移：旧版“统一每个至少 N 次”转成每个字符单独的条目
            LinkedHashMap<Character, Integer> legacy = new LinkedHashMap<Character, Integer>();
            int each = Math.max(1, cfg.requiredEach);
            for (int i = 0; i < cfg.requiredChars.length(); i++) {
                char ch = cfg.requiredChars.charAt(i);
                if (ch == ';' || ch == '=' || ch == ' ') {
                    continue;
                }
                Integer old = legacy.get(Character.valueOf(ch));
                legacy.put(Character.valueOf(ch),
                        Integer.valueOf(old == null ? each : old.intValue() + each));
            }
            cfg.requiredEntries = serializeRequiredEntries(legacy);
            cfg.requiredChars = "";
            cfg.requiredEach = 1;
        }
        cfg.lastCharType = clamp(sp.getInt("lastCharType", -1), -1, 2);
        cfg.firstLastDifferent = sp.getBoolean("firstLastDifferent", false);
        cfg.maxCharRepeat = clamp(sp.getInt("maxCharRepeat", 0), 0, MAX_LEN);
        cfg.customUpperChars = sp.getString("customUpperChars", "");
        cfg.customLowerChars = sp.getString("customLowerChars", "");
        cfg.customDigitChars = sp.getString("customDigitChars", "");
        cfg.passphrase = sp.getBoolean("passphrase", false);
        cfg.phraseWords = clamp(sp.getInt("phraseWords", 4), 2, 10);
        cfg.phraseSeparator = sp.getString("phraseSeparator", "-");
        if (!"".equals(cfg.phraseSeparator) && !"-".equals(cfg.phraseSeparator)
                && !".".equals(cfg.phraseSeparator) && !"_".equals(cfg.phraseSeparator)
                && !" ".equals(cfg.phraseSeparator)) {
            cfg.phraseSeparator = "-";
        }
        cfg.phraseCapitalize = sp.getBoolean("phraseCapitalize", true);
        cfg.phraseAddNumber = sp.getBoolean("phraseAddNumber", false);
        luckyMode = sp.getBoolean("luckyMode", false);
        luckyParts = clamp(sp.getInt("luckyParts", 2), 1, 3);
        if (luckyMode) {
            cfg.passphrase = false;
        }

        // v2 起每类数量由 fixed* 控制，min* 不再使用
        cfg.minUpper = 0;
        cfg.minLower = 0;
        cfg.minDigits = 0;
        cfg.minSymbols = 0;
        cfg.fixedUpper = sp.getInt("fixedUpper", -1);
        cfg.fixedLower = sp.getInt("fixedLower", -1);
        cfg.fixedDigits = sp.getInt("fixedDigits", -1);
        cfg.fixedSymbols = sp.getInt("fixedSymbols", -1);
        String composition = sp.getString("composition", null);
        if (composition != null) {
            String[] parts = composition.split(",");
            if (parts.length == 4) {
                try {
                    cfg.fixedUpper = Integer.parseInt(parts[0].trim());
                    cfg.fixedLower = Integer.parseInt(parts[1].trim());
                    cfg.fixedDigits = Integer.parseInt(parts[2].trim());
                    cfg.fixedSymbols = Integer.parseInt(parts[3].trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (!sp.contains("fixedUpper")) {
            // 首次启动 / 从 v1 迁移：启用的每类默认 1 个
            cfg.fixedUpper = cfg.useUpper ? 1 : -1;
            cfg.fixedLower = cfg.useLower ? 1 : -1;
            cfg.fixedDigits = cfg.useDigits ? 1 : -1;
            cfg.fixedSymbols = cfg.useSymbols ? 1 : -1;
        }
        // 关闭的类别不允许带固定数量，避免校验冲突
        if (!cfg.useUpper && cfg.fixedUpper > 0) {
            cfg.fixedUpper = -1;
        }
        if (!cfg.useLower && cfg.fixedLower > 0) {
            cfg.fixedLower = -1;
        }
        if (!cfg.useDigits && cfg.fixedDigits > 0) {
            cfg.fixedDigits = -1;
        }
        if (!cfg.useSymbols && cfg.fixedSymbols > 0) {
            cfg.fixedSymbols = -1;
        }
        // 容错：历史保存的非法配比（负数/单项超长/总和超长）在加载时收敛到合法范围
        cfg.fixedUpper = cfg.useUpper ? clampFixed(cfg.fixedUpper, cfg.length) : -1;
        cfg.fixedLower = cfg.useLower ? clampFixed(cfg.fixedLower, cfg.length) : -1;
        cfg.fixedDigits = cfg.useDigits ? clampFixed(cfg.fixedDigits, cfg.length) : -1;
        cfg.fixedSymbols = cfg.useSymbols ? clampFixed(cfg.fixedSymbols, cfg.length) : -1;
        if (enabledTypeCount() >= 2) {
            int n = enabledTypeCount();
            int reserved = requiredReservedSlots();
            cfg.length = clamp(cfg.length, Math.max(MIN_LEN, n) + reserved, MAX_LEN);
            for (int i = 0; i < 4; i++) {
                if (isTypeOn(i) && fixedOf(i) < 1) {
                    setFixed(i, 1);
                }
            }
            int target = clamp(cfg.length - reserved, Math.max(MIN_LEN, n), MAX_LEN);
            if (fixedSum() != target) {
                distributeToSum(target);
            }
            lastFixed[0] = Math.max(1, cfg.fixedUpper);
            lastFixed[1] = Math.max(1, cfg.fixedLower);
            lastFixed[2] = Math.max(1, cfg.fixedDigits);
            lastFixed[3] = Math.max(1, cfg.fixedSymbols);
        } else {
            lastFixed[0] = Math.max(1, cfg.fixedUpper);
            lastFixed[1] = Math.max(1, cfg.fixedLower);
            lastFixed[2] = Math.max(1, cfg.fixedDigits);
            lastFixed[3] = Math.max(1, cfg.fixedSymbols);
            cfg.fixedUpper = -1;
            cfg.fixedLower = -1;
            cfg.fixedDigits = -1;
            cfg.fixedSymbols = -1;
        }
        advancedOpen = sp.getBoolean("advancedOpen", false);
    }

    private void savePrefs() {
        syncInputs();
        SharedPreferences.Editor e = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
        e.putInt("len", cfg.length);
        e.putInt("count", cfg.count);
        e.putBoolean("upper", cfg.useUpper);
        e.putBoolean("lower", cfg.useLower);
        e.putBoolean("digits", cfg.useDigits);
        e.putBoolean("symbolsOn", cfg.useSymbols);
        e.putString("symbolChars", cfg.customSymbols);
        e.putString("extra", cfg.extraChars);
        e.putString("exclude", cfg.excludeChars);
        e.putBoolean("ambiguous", cfg.excludeAmbiguous);
        e.putBoolean("adjacent", cfg.noAdjacentRepeat);
        e.putBoolean("anyRepeat", cfg.noAnyRepeat);
        e.putBoolean("firstLetter", cfg.firstMustBeLetter);
        e.putString("required", cfg.requiredChars);
        e.putInt("reqEach", cfg.requiredEach);
        e.putString("requiredEntries", cfg.requiredEntries);
        e.putInt("lastCharType", cfg.lastCharType);
        e.putBoolean("firstLastDifferent", cfg.firstLastDifferent);
        e.putInt("maxCharRepeat", cfg.maxCharRepeat);
        e.putString("customUpperChars", cfg.customUpperChars);
        e.putString("customLowerChars", cfg.customLowerChars);
        e.putString("customDigitChars", cfg.customDigitChars);
        e.putBoolean("passphrase", cfg.passphrase);
        e.putInt("phraseWords", cfg.phraseWords);
        e.putString("phraseSeparator", cfg.phraseSeparator);
        e.putBoolean("phraseCapitalize", cfg.phraseCapitalize);
        e.putBoolean("phraseAddNumber", cfg.phraseAddNumber);
        e.putBoolean("luckyMode", luckyMode);
        e.putInt("luckyParts", luckyParts);
        e.putInt("fontSize", fontSize);
        e.putInt("pageSize", pageSize);
        e.putInt("scrollDir", scrollDir);
        e.putBoolean("compositionManual", manualComposition);
        e.putInt("uiMode", uiMode);
        e.putInt("fixedUpper", cfg.fixedUpper);
        e.putInt("fixedLower", cfg.fixedLower);
        e.putInt("fixedDigits", cfg.fixedDigits);
        e.putInt("fixedSymbols", cfg.fixedSymbols);
        e.putString("composition", cfg.fixedUpper + "," + cfg.fixedLower + ","
                + cfg.fixedDigits + "," + cfg.fixedSymbols);
        e.putBoolean("advancedOpen", advancedOpen);
        e.putBoolean("darkMode", UiKit.dark);
        e.putString("themeMode", themeMode);
        e.apply();
    }

    private void syncInputs() {
        if (etRequired != null) {
            cfg.requiredChars = etRequired.getText().toString();
        }
        if (etExclude != null) {
            cfg.excludeChars = etExclude.getText().toString();
        }
        if (etExtra != null) {
            cfg.extraChars = etExtra.getText().toString();
        }
        if (etSymbols != null) {
            cfg.customSymbols = etSymbols.getText().toString();
        }
        if (customUpperField != null) {
            cfg.customUpperChars = customUpperField.getText().toString();
        }
        if (customLowerField != null) {
            cfg.customLowerChars = customLowerField.getText().toString();
        }
        if (customDigitField != null) {
            cfg.customDigitChars = customDigitField.getText().toString();
        }
        if (maxRepeatField != null) {
            int v = clamp(parseInt(maxRepeatField.getText().toString(), cfg.maxCharRepeat), 0, MAX_LEN);
            if (v != cfg.maxCharRepeat) {
                cfg.maxCharRepeat = v;
                setFieldTextSilent(maxRepeatField, v);
            }
        }
        if (phraseWordsField != null) {
            int v = clamp(parseInt(phraseWordsField.getText().toString(), cfg.phraseWords), 2, 10);
            if (v != cfg.phraseWords) {
                cfg.phraseWords = v;
                setFieldTextSilent(phraseWordsField, v);
            }
        }
        // 数字框在生成/保存前统一校正，避免出现“框里显示 999，实际按 99 生成”
        boolean changed = false;
        boolean lengthChanged = false;
        if (lengthField != null && lengthField.getText().length() == 0) {
            setFieldTextSilent(lengthField, cfg.length);
        }
        if (countField != null && countField.getText().length() == 0) {
            setFieldTextSilent(countField, cfg.count);
        }
        for (int i = 0; i < 4; i++) {
            EditText f = typeFields[i];
            if (f != null && isTypeOn(i) && f.getText().length() == 0) {
                setFieldTextSilent(f, Math.max(0, fixedOf(i)));
            }
        }
        if (requiredEachField != null && requiredEachField.getText().length() == 0) {
            setFieldTextSilent(requiredEachField, Math.max(1, cfg.requiredEach));
        }
        if (lengthField != null) {
            int v = clamp(parseInt(lengthField.getText().toString(), cfg.length),
                    minLengthAllowed(), MAX_LEN);
            if (v != cfg.length) {
                cfg.length = v;
                syncing = true;
                setFieldText(lengthField, v);
                if (lengthSeek != null) {
                    lengthSeek.setProgress(v - MIN_LEN);
                }
                syncing = false;
                changed = true;
                lengthChanged = true;
            }
        }
        if (countField != null) {
            int v = clamp(parseInt(countField.getText().toString(), cfg.count), MIN_COUNT, MAX_COUNT);
            if (v != cfg.count) {
                cfg.count = v;
                syncing = true;
                setFieldText(countField, v);
                if (countSeek != null) {
                    countSeek.setProgress(v - MIN_COUNT);
                }
                syncing = false;
                changed = true;
            }
        }
        for (int i = 0; i < 4; i++) {
            EditText field = typeFields[i];
            if (!isTypeOn(i)) {
                if (fixedOf(i) > 0) {
                    setFixed(i, -1);
                }
                continue;
            }
            if (field == null) {
                continue;
            }
            int v = clamp(parseInt(field.getText().toString(), Math.max(1, fixedOf(i))), 1, MAX_LEN);
            if (v != fixedOf(i)) {
                setFixed(i, v);
                setFieldTextSilent(field, v);
                changed = true;
            }
        }
        if (requiredEachField != null) {
            int v = clamp(parseInt(requiredEachField.getText().toString(), cfg.requiredEach), 1, 10);
            if (v != cfg.requiredEach) {
                cfg.requiredEach = v;
                setFieldTextSilent(requiredEachField, v);
            }
        }
        if (lengthChanged && enabledTypeCount() >= 2) {
            distributeToSum(cfg.length);
        }
        if (enabledTypeCount() >= 2) {
            ensureCompositionConsistent();
        }
        syncTypeRowStates();
        if (changed || lengthChanged) {
            refreshRemaining();
            refreshPreview();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (!results.isEmpty()) {
            outState.putStringArrayList("results", new ArrayList<String>(results));
        }
        if (scrollView != null) {
            outState.putInt("scrollY", scrollView.getScrollY());
        }
        if (metaText != null) {
            outState.putString("meta", metaText.getText().toString());
        }
        if (!history.isEmpty()) {
            outState.putStringArrayList("history", new ArrayList<String>(history));
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        syncInputs();
        savePrefs();
    }

    // ------------------------------------------------------------------ 关于

    private void showAbout() {
        LinearLayout panel = UiKit.vbox(this);
        int hp = d(24);
        panel.setPadding(hp, d(6), hp, d(0));

        TextView version = UiKit.text(this, "版本 " + APP_VERSION + " · 纯本地随机密码生成器",
                13, UiKit.ACCENT);
        panel.addView(version, new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView intro = UiKit.text(this,
                "密码只在本机生成并保存在内存/剪贴板中，不联网、不上传。",
                11, UiKit.MUTED);
        panel.addView(intro, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(intro, 0, d(4), 0, d(10));

        TextView logTitle = UiKit.label(this, "更新记录");
        panel.addView(logTitle, new LinearLayout.LayoutParams(MATCH, WRAP));
        UiKit.margins(logTitle, 0, 0, 0, d(4));

        LinearLayout list = UiKit.vbox(this);
        for (int i = 0; i < CHANGELOG.length; i++) {
            if (i > 0) {
                addHairline(list, 0, 0);
            }
            LinearLayout row = UiKit.hbox(this);
            row.setPadding(0, d(8), 0, d(8));
            TextView ver = UiKit.text(this, "v" + CHANGELOG[i][0], 12, UiKit.ACCENT);
            UiKit.mono(ver);
            row.addView(ver, new LinearLayout.LayoutParams(d(48), WRAP));
            TextView note = UiKit.text(this, CHANGELOG[i][1], 11, UiKit.TEXT_2);
            row.addView(note, new LinearLayout.LayoutParams(0, WRAP, 1f));
            list.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        ScrollView logScroll = new ScrollView(this);
        logScroll.setVerticalScrollBarEnabled(true);
        logScroll.addView(list, new ScrollView.LayoutParams(MATCH, WRAP));
        panel.addView(logScroll, new LinearLayout.LayoutParams(MATCH, d(260)));

        new AlertDialog.Builder(this)
                .setTitle("关于密码生成器")
                .setView(panel)
                .setPositiveButton("知道了", null)
                .show();
    }

    private static int clamp(int v, int min, int max) {
        return v < min ? min : (v > max ? max : v);
    }

    private static int clampFixed(int v, int length) {
        if (v < 0) {
            return -1;
        }
        return Math.min(v, length);
    }

    /** 长度变短时把每类固定数量收敛到总和 ≤ 长度，保证仍能生成。 */
    private void normalizeFixedToLength() {
        int sum = fixedSum();
        while (sum > cfg.length) {
            int max = maxFixedValue();
            if (cfg.fixedUpper == max && cfg.fixedUpper > 0) {
                cfg.fixedUpper--;
            } else if (cfg.fixedLower == max && cfg.fixedLower > 0) {
                cfg.fixedLower--;
            } else if (cfg.fixedDigits == max && cfg.fixedDigits > 0) {
                cfg.fixedDigits--;
            } else if (cfg.fixedSymbols > 0) {
                cfg.fixedSymbols--;
            } else {
                break;
            }
            sum = fixedSum();
        }
    }

    private int fixedSum() {
        int sum = 0;
        for (int i = 0; i < 4; i++) {
            if (isTypeOn(i)) {
                sum += Math.max(0, fixedOf(i));
            }
        }
        return sum;
    }

    private int maxFixedValue() {
        return Math.max(Math.max(cfg.fixedUpper, cfg.fixedLower),
                Math.max(cfg.fixedDigits, cfg.fixedSymbols));
    }

    // ------------------------------------------------------------------ 强度条

    static class StrengthBar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int level;
        private int color = UiKit.ACCENT;

        StrengthBar(Context context) {
            super(context);
        }

        void setLevel(int level, int color) {
            this.level = Math.max(0, Math.min(4, level));
            this.color = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            int segs = 4;
            float gap = UiKit.dp(getContext(), 4);
            float segW = (w - gap * (segs - 1)) / segs;
            float r = h / 2f;
            for (int i = 0; i < segs; i++) {
                paint.setColor(i < level ? color : UiKit.HAIRLINE);
                float left = i * (segW + gap);
                canvas.drawRoundRect(left, 0, left + segW, h, r, r, paint);
            }
        }
    }
}
