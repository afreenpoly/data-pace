package in.afreen.datapace;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

final class WidgetAppearance {
    private static final String OPACITY = "widget_background_opacity";

    private static int opacity(Context context) {
        return Tracker.prefs(context).getInt(OPACITY, 100);
    }

    private static int alpha(int percent) {
        return Math.round(255f * percent / 100);
    }

    static int backgroundAlpha(Context context) {
        return alpha(opacity(context));
    }

    static Dialog show(Activity activity, Integer progress) {
        Ui u = new Ui(activity);
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = u.column();
        form.setPadding(u.dp(22), u.dp(22), u.dp(22), u.dp(14));
        scroll.addView(form);
        dialog.setContentView(scroll);
        u.add(form, u.text(activity.getString(R.string.widget_appearance), 22, u.ink, 650), 0);

        // Use the widget's own views and a sample wallpaper, even before a plan is set up.
        FrameLayout stage = new FrameLayout(activity);
        GradientDrawable wallpaper = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF564584, 0xFF254574, 0xFF176380});
        wallpaper.setCornerRadius(u.dp(20));
        stage.setBackground(wallpaper);
        stage.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        View preview = activity.getLayoutInflater().inflate(R.layout.widget_pace, stage, false);
        TextView amount = preview.findViewById(R.id.widget_value);
        amount.setText(R.string.widget_example);
        ImageView surface = preview.findViewById(R.id.widget_surface);
        stage.addView(preview, new FrameLayout.LayoutParams(u.dp(152), u.dp(100), Gravity.CENTER));
        u.add(form, stage, 18);
        u.add(form, u.text(activity.getString(R.string.widget_preview_note), 13, u.muted, 400), 10);

        SeekBar slider = new SeekBar(activity);
        slider.setId(R.id.widget_opacity);
        slider.setMax(100);
        slider.setMinimumHeight(u.dp(48));
        LinearLayout row = u.row();
        TextView label = u.text(activity.getString(R.string.widget_opacity), 15, u.ink, 550);
        label.setLabelFor(slider.getId());
        u.stretch(row, label);
        TextView percent = u.text("", 16, u.accent, 600);
        row.addView(percent);
        u.add(form, row, 20);
        u.add(form, slider, 0);
        u.add(form, u.text(activity.getString(R.string.widget_opacity_note), 13, u.muted, 400), 0);
        slider.setProgress(progress == null ? opacity(activity) : progress);
        surface.setImageAlpha(alpha(slider.getProgress()));
        percent.setText(activity.getString(R.string.widget_percentage, slider.getProgress()));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                surface.setImageAlpha(alpha(value));
                percent.setText(activity.getString(R.string.widget_percentage, value));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });

        u.add(form, u.button(activity.getString(R.string.widget_save), true, () -> {
            Context app = activity.getApplicationContext();
            Tracker.prefs(app).edit().putInt(OPACITY, slider.getProgress()).apply();
            dialog.dismiss();
            Tracker.load(app, reading -> PaceWidget.render(app, reading));
        }), 20);
        TextView cancel = u.center(activity.getString(android.R.string.cancel), 15, u.muted, 550);
        cancel.setMinHeight(u.dp(48));
        u.clickable(cancel, Color.TRANSPARENT, 24, dialog::dismiss);
        u.add(form, cancel, 2);

        Window window = dialog.getWindow();
        window.setBackgroundDrawable(u.shape(u.card, 28));
        dialog.show();
        int width = Math.min(430, activity.getResources().getConfiguration().screenWidthDp - 32);
        window.setLayout(u.dp(width), WRAP_CONTENT);
        return dialog;
    }
}
