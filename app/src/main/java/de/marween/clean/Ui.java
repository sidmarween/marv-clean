package de.marween.clean;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = 0xFF0F1419, CARD = 0xFF1B232C, CARD2 = 0xFF243040;
    static final int ACCENT = 0xFF42A5F5, TEXT = 0xFFECEFF1, SUB = 0xFF90A4AE;
    static final int RED = 0xFFE53935, GREEN = 0xFF43A047, YELLOW = 0xFFFFD54F;

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static Button button(Context c, String s, int bg) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(0xFFFFFFFF);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(round(bg, dp(c, 14)));
        b.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        b.setStateListAnimator(null);
        return b;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(CARD, dp(c, 16)));
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    static LinearLayout.LayoutParams mw(Context c, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, topDp);
        return lp;
    }

    /** Pads a root view so content stays clear of status and navigation bar (edge-to-edge). */
    static void insets(View v, int extraDp) {
        int e = dp(v.getContext(), extraDp);
        v.setOnApplyWindowInsetsListener((view, in) -> {
            android.graphics.Insets s = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(s.left + e, s.top + e, s.right + e, s.bottom + e);
            return in;
        });
    }

    static String mb(long bytes) {
        if (bytes >= 1024L * 1024 * 1024) return String.format(java.util.Locale.GERMANY, "%.1f GB", bytes / 1073741824.0);
        return String.format(java.util.Locale.GERMANY, "%.0f MB", bytes / 1048576.0);
    }

    static TextView center(TextView t) { t.setGravity(Gravity.CENTER); return t; }
}
