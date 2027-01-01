package in.afreen.datapace;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Decorative dial. Its exact value is also exposed as accessible text. */
final class Dial extends View {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Ui u;
    private final float fraction;
    private final boolean warning;

    public Dial(Context context) { this(new Ui(context), 0, false); }

    Dial(Ui u, double fraction, boolean warning) {
        super(u.c);
        this.u = u;
        this.fraction = (float) fraction;
        this.warning = warning;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        float d = Math.min(getWidth(), getHeight() * 1.12f);
        float stroke = d * .069f;
        float radius = (d - stroke) * .5f - 2;
        canvas.translate(getWidth() / 2f, d / 2f);
        oval.set(-radius, -radius, radius, radius);
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeWidth(stroke);
        brush.setStrokeCap(Paint.Cap.ROUND);
        brush.setColor(warning ? u.warning : u.track);
        canvas.drawArc(oval, 135, 270, false, brush);
        if (fraction > 0) {
            brush.setColor(u.accent);
            canvas.drawArc(oval, 135, 270 * fraction, false, brush);
            double angle = Math.toRadians(135 + 270 * fraction);
            brush.setStyle(Paint.Style.FILL);
            brush.setColor(u.onAccent);
            canvas.drawCircle((float)Math.cos(angle)*radius, (float)Math.sin(angle)*radius,
                    stroke * .22f, brush);
        }
        float outer = radius - stroke * .93f;
        brush.setStyle(Paint.Style.STROKE);
        brush.setColor(warning ? u.amber : u.muted);
        canvas.rotate(135);
        for (int i = 0; i <= 36; i++) {
            boolean major = (i % 6) == 0;
            brush.setStrokeWidth(u.dp(major ? 1.5f : 1));
            brush.setAlpha(major ? 100 : 52);
            canvas.drawLine(outer, 0, outer - u.dp(major ? 6 : 3), 0, brush);
            canvas.rotate(7.5f);
        }
    }
}
