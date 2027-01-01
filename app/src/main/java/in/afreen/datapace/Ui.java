package in.afreen.datapace;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

final class Ui {
    final Context c;
    final int bg, card, ink, muted, accent, onAccent, tint, track, amber, warning;
    final boolean dark;
    Ui(Context context) {
        c = context;
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        bg = c.getColor(R.color.canvas);
        card = c.getColor(R.color.card);
        ink = c.getColor(R.color.ink);
        muted = c.getColor(R.color.muted);
        accent = c.getColor(R.color.accent);
        tint = c.getColor(R.color.tint);
        track = c.getColor(R.color.track);
        onAccent = c.getColor(R.color.on_accent);
        amber = c.getColor(R.color.amber);
        warning = c.getColor(R.color.warning);
    }
    int dp(float v) { return Math.round(c.getResources().getDisplayMetrics().density * v); }
    int sp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
            v, c.getResources().getDisplayMetrics())); }

    GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    void clickable(View v, int fill, int radius, Runnable action) {
        v.setFocusable(true);
        v.setOnClickListener(button -> action.run());
        v.setBackground(new RippleDrawable(ColorStateList.valueOf((ink & 0x00ffffff) | 0x20000000),
                shape(fill, radius), shape(Color.WHITE, radius)));
    }

    LinearLayout column() {
        LinearLayout layout = new LinearLayout(c);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }
    LinearLayout row() {
        LinearLayout layout = new LinearLayout(c);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }
    void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        lp.topMargin = dp(top);
        parent.addView(child, lp);
    }
    void stretch(LinearLayout parent, View child) {
        parent.addView(child, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
    }
    TextView text(String s, float size, int color, int weight) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        t.setIncludeFontPadding(false);
        t.setFontFeatureSettings("tnum");
        return t;
    }
    TextView fit(String s, int maxSp, int minDp, int color, int weight) {
        TextView t = text(s, maxSp, color, weight);
        t.setMaxLines(1);
        t.setAutoSizeTextTypeUniformWithConfiguration(dp(minDp), Math.max(dp(minDp)+1,sp(maxSp)),
                1, TypedValue.COMPLEX_UNIT_PX);
        return t;
    }
    TextView center(String s, float size, int color, int weight) {
        TextView t = text(s, size, color, weight);
        t.setGravity(Gravity.CENTER);
        return t;
    }
    TextView button(String s, boolean primary, Runnable action) {
        TextView t = center(s, 15, primary ? onAccent : accent, 600);
        t.setMinHeight(dp(48));
        t.setPadding(dp(12), dp(8), dp(12), dp(8));
        clickable(t, primary ? accent : tint, 26, action);
        return t;
    }
    Drawable drawable(int id, int color, int size) {
        Drawable d = c.getDrawable(id).mutate();
        d.setTint(color);
        d.setBounds(0, 0, dp(size), dp(size));
        return d;
    }
    ImageView icon(int id, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(id);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }
    ImageView action(int id, String label, Runnable action) {
        ImageView v = icon(id, ink);
        v.setPadding(dp(13),dp(13),dp(13),dp(13));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        v.setContentDescription(label);
        clickable(v, Color.TRANSPARENT, 24, action);
        return v;
    }
}
