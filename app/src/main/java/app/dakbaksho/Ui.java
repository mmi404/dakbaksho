package app.dakbaksho;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DecimalStyle;
import java.util.Locale;

/** Small shared helpers: size, colour, language, dates. */
final class Ui {
    static final int BOX = 0xFFCB1F1C, IRON = 0xFF1D1918, SLOT = 0xFF050303,
            ENAMEL = 0xFFF7F4EC, ENVELOPE = 0xFFF2C14B, ENVELOPE_DARK = 0xFFDDA62C,
            PAPER = 0xFFFBFCFD, RULE = 0xFFBBD0EA, MARGIN = 0xFFE59A9A,
            INK = 0xFF1C2E70, BLACK = 0xFF2B1B12, MUTED = 0xFF5C5F6E;
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("app", Context.MODE_PRIVATE);
    }

    static boolean bangla(Context c) {
        return "bn".equals(c.getResources().getConfiguration().getLocales().get(0).getLanguage());
    }

    static String date(Context c, LocalDate d) {
        Locale l = bangla(c) ? new Locale("bn", "BD") : Locale.ENGLISH;
        return DateTimeFormatter.ofPattern("d MMMM yyyy", l)
                .withDecimalStyle(bangla(c) ? DecimalStyle.STANDARD.withZeroDigit('০') : DecimalStyle.STANDARD)
                .format(d);
    }

    static TextView text(Context c, CharSequence s, float sp, int color, Typeface face) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (face != null) t.setTypeface(face);
        return t;
    }

    static TextView button(Context c, int label, int fill, int color, Runnable tap) {
        TextView t = text(c, c.getString(label), 16, color, MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 48));
        t.setPadding(dp(c, 18), dp(c, 8), dp(c, 18), dp(c, 8));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(c, 4));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(c, 4));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(color & 0x33FFFFFF), shape, mask));
        t.setAccessibilityDelegate(BUTTON);
        t.setOnClickListener(v -> tap.run());
        return t;
    }

    static final View.AccessibilityDelegate BUTTON = new View.AccessibilityDelegate() {
        @Override
        public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo i) {
            super.onInitializeAccessibilityNodeInfo(v, i);
            i.setClassName("android.widget.Button");
        }
    };

    /** Draws behind the system bars; top and bottom (or root itself) are padded clear of them and the keyboard. */
    @SuppressWarnings("deprecation")
    static void edgeToEdge(Activity a, View root, View top, View bottom) {
        if (Build.VERSION.SDK_INT >= 30) a.getWindow().setDecorFitsSystemWindows(false);
        else root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | a.getWindow().getDecorView().getSystemUiVisibility());
        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = in.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                pad(root, top, bottom, i.left, i.top, i.right, i.bottom);
            } else {
                pad(root, top, bottom, in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                        in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            }
            return in;
        });
    }

    private static void pad(View root, View top, View bottom, int l, int t, int r, int b) {
        root.setPadding(l, top == root ? t : 0, r, bottom == root ? b : 0);
        if (top != root) top.setPadding(0, t, 0, 0);
        if (bottom != root) bottom.setPadding(0, 0, 0, b);
    }

    static void shake(View v) {
        v.animate().cancel();
        android.animation.ObjectAnimator.ofFloat(v, "translationX",
                0, dp(v.getContext(), 10), -dp(v.getContext(), 9), dp(v.getContext(), 5), 0)
                .setDuration(320).start();
        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
    }
}
