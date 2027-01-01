package in.afreen.datapace;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.util.SizeF;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** One local reading supplies all widget instances and launcher grid sizes. */
public final class PaceWidget extends AppWidgetProvider {
    static int titleFor(Budget budget) {
        return budget.overToday() ? R.string.widget_over
                : budget.empty() ? R.string.widget_empty : R.string.widget_left;
    }

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        Context app = context.getApplicationContext();
        PendingResult pending = goAsync();
        Handler main = new Handler(Looper.getMainLooper());
        AtomicBoolean finished = new AtomicBoolean();
        Runnable finish = () -> {
            if (finished.compareAndSet(false, true) && pending != null) pending.finish();
        };
        // Always release the broadcast before the receiver deadline, even if Android
        // takes too long to answer. A late reading may still replace the retry state.
        Runnable timeout = () -> {
            try {
                render(app, new Reading(State.ERROR, null, null, Instant.now()));
            } finally {
                finish.run();
            }
        };
        main.postDelayed(timeout, 8_000);
        Tracker.load(app, reading -> {
            main.removeCallbacks(timeout);
            try {
                render(app, reading);
            } finally {
                finish.run();
            }
        });
    }

    public static void render(Context context, Reading reading) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, PaceWidget.class));
        if (ids.length == 0) return;

        Intent intent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open = PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        String label = context.getString(R.string.widget_data);
        String value;
        boolean warning = false;
        RemoteViews base = new RemoteViews(context.getPackageName(), R.layout.widget_pace);
        if (reading.state == State.READY) {
            Budget budget = reading.budget;
            warning = budget.empty() || budget.overToday();
            label = context.getString(titleFor(budget));
            double amount = Math.abs(budget.leftTodayMb());
            value = amount >= 1000 ? Budget.data(amount)
                    : context.getString(R.string.widget_amount, budget.todayAmount());
            base.setImageViewBitmap(R.id.widget_gauge, ring(context, budget));
        } else {
            int action = switch (reading.state) {
                case NO_PLAN -> R.string.widget_no_plan;
                case UPCOMING -> R.string.widget_upcoming;
                case EXPIRED -> R.string.widget_expired;
                case DENIED -> R.string.widget_denied;
                default -> R.string.widget_error;
            };
            value = context.getString(action);
        }

        String spokenLabel = reading.state == State.READY
                ? context.getString(R.string.widget_label_time, label, reading.time) : label;
        base.setOnClickPendingIntent(android.R.id.background, open);
        base.setContentDescription(android.R.id.background,
                context.getString(R.string.widget_accessibility, spokenLabel, value));
        base.setTextViewText(R.id.widget_label, label);
        base.setTextViewText(R.id.widget_value, value);
        base.setTextColor(R.id.widget_label, context.getColor(
                warning ? R.color.widget_warning : R.color.widget_label));
        base.setInt(R.id.widget_surface, "setImageAlpha", WidgetAppearance.backgroundAlpha(context));
        base.setViewVisibility(R.id.widget_gauge, reading.state == State.READY ? View.VISIBLE : View.GONE);

        // One UI's grid and display zoom determine the usable width, not just cell count.
        manager.updateAppWidget(ids, new RemoteViews(Map.of(
                new SizeF(92, 42), sized(base, 42, 0),
                new SizeF(110, 42), sized(base, 42, 30),
                new SizeF(116, 50), sized(base, 50, 36),
                new SizeF(140, 56), sized(base, 56, 42),
                new SizeF(166, 62), sized(base, 62, 48))));
    }

    private static RemoteViews sized(RemoteViews source, int height, int diameter) {
        RemoteViews views = new RemoteViews(source);
        views.setViewLayoutHeight(R.id.widget_capsule, height, TypedValue.COMPLEX_UNIT_DIP);
        if (diameter == 0) views.setViewVisibility(R.id.widget_gauge, View.GONE);
        else {
            views.setViewLayoutWidth(R.id.widget_gauge, diameter, TypedValue.COMPLEX_UNIT_DIP);
            views.setViewLayoutHeight(R.id.widget_gauge, diameter, TypedValue.COMPLEX_UNIT_DIP);
        }
        return views;
    }

    /** Match the sample in widget_track.xml. Only the blue arc represents available data. */
    private static Bitmap ring(Context context, Budget budget) {
        Bitmap image = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.scale(192f / 36, 192f / 36);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(8);
        paint.setColor(context.getColor(budget.overToday() ? R.color.widget_warning : R.color.widget_track));
        canvas.drawCircle(18, 18, 14, paint);
        paint.setShader(new LinearGradient(0, 0, 0, 36, context.getColor(R.color.widget_blue),
                context.getColor(R.color.widget_cyan), Shader.TileMode.CLAMP));
        canvas.drawArc(4, 4, 32, 32, -90, (float) (360 * budget.remainingFraction()), false, paint);
        return image;
    }
}
