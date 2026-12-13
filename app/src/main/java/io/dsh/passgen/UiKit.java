package io.dsh.passgen;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.Typeface;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 极简风格 UI 工具：双主题调色板、圆角背景、水波纹、常用控件。
 * 主题在 {@link #applyTheme(boolean)} 中切换，所有颜色读取静态字段，
 * 因此切换主题后需要重建界面（MainActivity 用 recreate()）。
 */
final class UiKit {

    static boolean dark = true;

    static int BG;
    static int SURFACE;
    static int SURFACE_2;
    static int HAIRLINE;
    static int TEXT;
    static int TEXT_2;
    static int MUTED;
    static int ACCENT;
    static int ON_ACCENT;
    static int WARN;
    static int ORANGE;
    static int DANGER;
    static int TRACK;
    static int INPUT_LINE;
    static int TYPE_UPPER;
    static int TYPE_LOWER;
    static int TYPE_DIGITS;
    static int TYPE_SYMBOLS;

    static {
        applyTheme(true);
    }

    private UiKit() {
    }

    static void applyTheme(boolean isDark) {
        dark = isDark;
        if (isDark) {
            BG = 0xFF08090B;
            SURFACE = 0xFF121418;
            SURFACE_2 = 0xFF1A1D23;
            HAIRLINE = 0xFF22262E;
            TEXT = 0xFFF1F5F9;
            TEXT_2 = 0xFF98A2B3;
            MUTED = 0xFF5C6675;
            ACCENT = 0xFF4EE1A0;
            ON_ACCENT = 0xFF04140C;
            WARN = 0xFFFBBF24;
            ORANGE = 0xFFF59E0B;
            DANGER = 0xFFF87171;
            TRACK = 0xFF2A303A;
            INPUT_LINE = 0xFF343C48;
            TYPE_UPPER = 0xFFA78BFA;
            TYPE_LOWER = 0xFF60A5FA;
            TYPE_DIGITS = 0xFFFBBF24;
            TYPE_SYMBOLS = 0xFFF472B6;
        } else {
            BG = 0xFFF7F8FA;
            SURFACE = 0xFFFFFFFF;
            SURFACE_2 = 0xFFF0F2F6;
            HAIRLINE = 0xFFD7DCE3;
            TEXT = 0xFF0F172A;
            TEXT_2 = 0xFF475569;
            MUTED = 0xFF64748B;
            ACCENT = 0xFF047857;
            ON_ACCENT = 0xFFFFFFFF;
            WARN = 0xFFB45309;
            ORANGE = 0xFFB45309;
            DANGER = 0xFFDC2626;
            TRACK = 0xFFCBD5E1;
            INPUT_LINE = 0xFFC3CAD4;
            TYPE_UPPER = 0xFF7C3AED;
            TYPE_LOWER = 0xFF2563EB;
            TYPE_DIGITS = 0xFFB45309;
            TYPE_SYMBOLS = 0xFFDB2777;
        }
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    static int sp(Context c, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value,
                c.getResources().getDisplayMetrics()));
    }

    static int rippleColor() {
        return dark ? 0x26FFFFFF : 0x1A000000;
    }

    static GradientDrawable shape(int color, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static GradientDrawable shape(int color, float radiusDp, float strokeDp, int strokeColor, Context c) {
        GradientDrawable g = shape(color, radiusDp, c);
        g.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor);
        return g;
    }

    static GradientDrawable capsule(int color, Context c) {
        return shape(color, 999, c);
    }

    static Drawable circle(int color, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    static Drawable ripple(Drawable content) {
        int color = rippleColor();
        return new RippleDrawable(ColorStateList.valueOf(color), content, null);
    }

    static Drawable ripple(Drawable content, int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), content, null);
    }

    /** 带圆角裁剪的水波纹，避免方形波纹溢出圆角。 */
    static Drawable rippleRounded(Drawable content, float radiusDp, Context c) {
        Drawable mask = shape(0xFFFFFFFF, radiusDp, c);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor()), content, mask);
    }

    /** 圆形水波纹（图标按钮）。 */
    static Drawable rippleCircle(Drawable content, Context c) {
        Drawable mask = circle(0xFFFFFFFF, c);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor()), content, mask);
    }

    /** 极简输入框：只保留一条底部细线。 */
    static Drawable bottomLine(final Context c, final int color) {
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                int h = Math.max(1, dp(c, 1));
                paint.setColor(color);
                canvas.drawRect(b.left, b.bottom - h, b.right, b.bottom, paint);
            }

            @Override
            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(ColorFilter colorFilter) {
                paint.setColorFilter(colorFilter);
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
    }

    static Drawable verticalFade(int fromColor, int toColor) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{fromColor, toColor});
        return g;
    }

    static TextView text(Context c, CharSequence s, float sizeSp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        return t;
    }

    static TextView label(Context c, CharSequence s) {
        TextView t = text(c, s, 11, TEXT_2);
        t.setLetterSpacing(0.12f);
        return t;
    }

    static void medium(TextView t) {
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    static void bold(TextView t) {
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    }

    static void mono(TextView t) {
        t.setTypeface(Typeface.MONOSPACE);
    }

    static TextView iconButton(Context c, CharSequence glyph) {
        TextView t = text(c, glyph, 18, TEXT_2);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rippleCircle(circle(0x00000000, c), c));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    static TextView primaryButton(Context c, CharSequence label) {
        TextView t = text(c, label, 16, ON_ACCENT);
        t.setGravity(Gravity.CENTER);
        medium(t);
        t.setBackground(rippleRounded(shape(ACCENT, 28, c), 28, c));
        t.setClickable(true);
        t.setFocusable(true);
        if (Build.VERSION.SDK_INT >= 21) {
            t.setElevation(dp(c, 6));
        }
        return t;
    }

    static EditText numberEdit(Context c, float sizeSp, int widthDp, int color) {
        EditText e = new EditText(c);
        e.setTextSize(sizeSp);
        e.setTextColor(color);
        e.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        e.setSingleLine(true);
        e.setBackground(bottomLine(c, INPUT_LINE));
        e.setPadding(0, dp(c, 4), 0, dp(c, 4));
        e.setIncludeFontPadding(false);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        if (widthDp > 0) {
            e.setWidth(dp(c, widthDp));
        }
        return e;
    }

    static EditText input(Context c, String hint, String value) {
        EditText e = new EditText(c);
        e.setTextSize(15);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setHint(hint);
        e.setText(value == null ? "" : value);
        e.setSingleLine(true);
        e.setBackground(shape(SURFACE_2, 12, c));
        int padH = dp(c, 12), padV = dp(c, 10);
        e.setPadding(padH, padV, padH, padV);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        return e;
    }

    static void tintSwitch(Switch s) {
        if (Build.VERSION.SDK_INT >= 21) {
            s.setThumbTintList(new ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                    new int[]{ACCENT, dark ? 0xFFB9C5D2 : 0xFFFFFFFF}));
            s.setTrackTintList(new ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                    new int[]{dark ? 0x884EE1A0 : 0x6659D8A7, TRACK}));
            s.setShowText(false);
        }
    }

    static void tintSeekBar(SeekBar sb) {
        if (Build.VERSION.SDK_INT >= 21) {
            sb.setProgressTintList(ColorStateList.valueOf(ACCENT));
            sb.setThumbTintList(ColorStateList.valueOf(ACCENT));
            sb.setProgressBackgroundTintList(ColorStateList.valueOf(TRACK));
        }
    }

    static LinearLayout vbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout hbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static void margins(View v, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (p instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) p).setMargins(left, top, right, bottom);
            v.setLayoutParams(p);
        }
    }

    static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }
}
