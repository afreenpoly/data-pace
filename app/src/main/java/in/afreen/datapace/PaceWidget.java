package in.afreen.datapace;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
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
        Bitmap fill = null;
        if (reading.state == State.READY) {
            Budget budget = reading.budget;
            warning = budget.empty() || budget.overToday();
            label = context.getString(R.string.widget_label_time,
                    context.getString(titleFor(budget)), reading.time);
            value = budget.todayAmount() + " MB";
            fill = arc(budget.remainingFraction());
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

        RemoteViews base = new RemoteViews(context.getPackageName(), R.layout.widget_pace);
        base.setOnClickPendingIntent(android.R.id.background, open);
        base.setContentDescription(android.R.id.background,
                context.getString(R.string.widget_accessibility, label, value));
        base.setTextViewText(R.id.widget_label, label);
        base.setTextViewText(R.id.widget_value, value);
        // Resolve these colors in the launcher, so a theme change also recolors cached views.
        base.setColor(R.id.widget_label, "setTextColor",
                warning ? R.color.widget_warning : R.color.widget_mint);
        base.setColor(R.id.widget_value, "setTextColor",
                warning ? R.color.widget_warning : R.color.widget_ink);
        base.setImageViewBitmap(R.id.widget_gauge, fill);

        // One UI's grid and display zoom determine the usable width, not just cell count.
        RemoteViews narrow = new RemoteViews(base);
        narrow.setViewVisibility(R.id.widget_gauge, View.GONE);
        base.setViewVisibility(R.id.widget_gauge, View.VISIBLE);
        RemoteViews wide = new RemoteViews(base);
        base.setViewLayoutWidth(R.id.widget_gauge, 28, TypedValue.COMPLEX_UNIT_DIP);
        base.setViewLayoutHeight(R.id.widget_gauge, 28, TypedValue.COMPLEX_UNIT_DIP);
        wide.setViewLayoutWidth(R.id.widget_gauge, 40, TypedValue.COMPLEX_UNIT_DIP);
        wide.setViewLayoutHeight(R.id.widget_gauge, 40, TypedValue.COMPLEX_UNIT_DIP);
        manager.updateAppWidget(ids, new RemoteViews(Map.of(
                new SizeF(100, 42), narrow,
                new SizeF(140, 42), base,
                new SizeF(158, 48), wide)));
    }

    /** Matches widget_track.xml. The ImageView supplies the day/night tint. */
    private static Bitmap arc(double fraction) {
        Bitmap mask = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(mask);
        canvas.scale(4, 4);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if (fraction > 0) canvas.drawArc(3, 5, 33, 35, 135,
                (float) (270 * fraction), false, paint);
        return mask;
    }
}
