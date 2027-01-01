package in.afreen.datapace;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.UiModeManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

public final class MainActivity extends Activity {
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = () -> refresh(false);
    private Ui u;
    private LinearLayout content;
    private ImageView reload;
    private int generation;
    private boolean resumed;
    private PlanEditor editor;
    private Dialog appearanceDialog;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        u = new Ui(this);
        getWindow().setDecorFitsSystemWindows(false);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(u.bg);
        scroll.setOnApplyWindowInsetsListener((v,insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
        FrameLayout host = new FrameLayout(this);
        scroll.addView(host, MATCH_PARENT, WRAP_CONTENT);
        LinearLayout root = u.column();
        int width = Math.min(getResources().getConfiguration().screenWidthDp, 480);
        int gutter = u.dp(width < 350 ? 16 : 22);
        root.setPadding(gutter,u.dp(8),gutter,u.dp(10));
        host.addView(root,new FrameLayout.LayoutParams(u.dp(width),WRAP_CONTENT,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        u.add(root,header(),0);
        content = u.column();
        u.add(root,content,0);
        TextView widget = u.center(getString(R.string.widget_appearance),14,u.accent,600);
        widget.setMinHeight(u.dp(48));
        widget.setCompoundDrawables(u.drawable(R.drawable.ic_widget,u.accent,18),null,null,null);
        widget.setCompoundDrawablePadding(u.dp(8));
        widget.setPadding(u.dp(16),0,u.dp(16),0);
        u.clickable(widget,u.tint,24,() -> showAppearance(null));
        LinearLayout.LayoutParams appearance = new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT);
        appearance.gravity = Gravity.CENTER_HORIZONTAL;
        appearance.topMargin = u.dp(8);
        root.addView(widget,appearance);
        u.add(content,u.center("Reading your plan…",16,u.muted,500),92);
        setContentView(scroll);
        if (saved != null && saved.getBoolean("editing")) editPlan(saved);
        if (saved != null && saved.containsKey("opacity")) showAppearance(saved.getInt("opacity"));
    }

    @Override protected void onSaveInstanceState(Bundle bundle) {
        if (editor != null) editor.saveState(bundle);
        if (appearanceDialog != null && appearanceDialog.isShowing()) {
            android.widget.SeekBar slider = appearanceDialog.findViewById(R.id.widget_opacity);
            bundle.putInt("opacity",slider.getProgress());
        }
        super.onSaveInstanceState(bundle);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        refresh(false);
    }
    @Override protected void onPause() {
        resumed = false;
        generation++;
        main.removeCallbacks(tick);
        super.onPause();
    }
    @Override protected void onDestroy() {
        if (editor != null) editor.dismiss();
        if (appearanceDialog != null) appearanceDialog.dismiss();
        super.onDestroy();
    }

    private LinearLayout header() {
        LinearLayout row = u.row();
        ImageView logo = u.icon(R.drawable.ic_meter,u.onAccent);
        logo.setBackground(u.shape(u.accent,20));
        logo.setPadding(u.dp(4),u.dp(4),u.dp(4),u.dp(4));
        row.addView(logo,u.dp(31),u.dp(31));
        TextView name = u.text("Data Pace",21,u.ink,700);
        name.setLetterSpacing(-.03f);
        name.setPadding(u.dp(7),0,0,0);
        u.stretch(row,name);
        row.addView(u.action(u.dark ? R.drawable.ic_sun : R.drawable.ic_moon,
                u.dark ? "Use light theme" : "Use dark theme", () ->
                getSystemService(UiModeManager.class).setApplicationNightMode(u.dark ?
                        UiModeManager.MODE_NIGHT_NO : UiModeManager.MODE_NIGHT_YES)),u.dp(48),u.dp(48));
        reload = u.action(R.drawable.ic_refresh,"Refresh mobile data",() -> refresh(true));
        row.addView(reload,u.dp(48),u.dp(48));
        return row;
    }

    private void refresh(boolean manual) {
        if (!resumed) return;
        main.removeCallbacks(tick);
        int request = ++generation;
        reload.setEnabled(false);
        reload.setAlpha(.5f);
        if (manual) {
            reload.setRotation(0);
            reload.animate().rotation(360).setDuration(440).start();
        }
        Tracker.load(this, reading -> {
            if (!resumed || request != generation) return;
            reload.setEnabled(true);
            reload.setAlpha(1f);
            content.removeAllViews();
            if (reading.state == State.READY) dashboard(reading);
            else message(reading);
            PaceWidget.render(this,reading);
            if (reading.state == State.READY || reading.state == State.UPCOMING) {
                Instant now = Instant.now();
                Instant boundary = reading.state == State.UPCOMING ? reading.plan.activation() :
                        reading.now.atZone(Plan.ZONE).toLocalDate().plusDays(1).atStartOfDay(Plan.ZONE).toInstant();
                long delay = Duration.between(now,boundary).toMillis() + 100;
                main.postDelayed(tick,Math.max(500,Math.min(delay,60_000)));
            }
        });
    }

    private void dashboard(Reading r) {
        Budget b = r.budget;
        boolean empty = b.empty();
        boolean over = b.overToday();
        String label = getString(PaceWidget.titleFor(b));
        String amount = b.todayAmount();
        int color = empty || over ? u.amber : u.ink;
        int d = Math.min(u.dp(252),u.dp(getResources().getConfiguration().screenWidthDp - 56));
        int height = Math.round(d*.9f);
        FrameLayout hero = new FrameLayout(this);
        hero.addView(new Dial(u,b.remainingFraction(),over||empty),
                new FrameLayout.LayoutParams(d,height,Gravity.CENTER_HORIZONTAL));
        LinearLayout center = u.column();
        center.setGravity(Gravity.CENTER);
        center.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        center.setContentDescription(label + ", " + amount + " megabytes");
        TextView title = u.fit(label,16,12,over||empty ? u.amber : u.muted,500);
        title.setGravity(Gravity.CENTER);
        center.addView(title,MATCH_PARENT,(int)(d*.105f));
        TextView number = u.fit(amount,56,16,color,700);
        number.setLetterSpacing(-.045f);
        number.setGravity(Gravity.CENTER);
        center.addView(number,MATCH_PARENT,(int)(d*.285f));
        TextView unit = u.fit("MB",18,12,color,600);
        unit.setGravity(Gravity.CENTER);
        center.addView(unit,MATCH_PARENT,(int)(d*.108f));
        FrameLayout.LayoutParams cell = new FrameLayout.LayoutParams((int)(d*.636f),WRAP_CONTENT,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        cell.topMargin = (int)(d*.267f);
        hero.addView(center,cell);
        u.add(content,hero,20);

        LinearLayout numbers = u.row();
        boolean adjustedToday = !r.plan.daily && r.plan.balanceToday(r.now);
        String usageLabel = adjustedToday ? "Used since " +
                DateTimeFormatter.ofPattern("HH:mm",Locale.ENGLISH).withZone(Plan.ZONE).format(r.plan.balanceAt)
                : "Used today";
        u.stretch(numbers,stat(Budget.mb(b.usedMb()),usageLabel));
        View line = new View(this);
        line.setBackgroundColor(u.track);
        numbers.addView(line,u.dp(1),u.dp(34));
        u.stretch(numbers,stat(Budget.mb(b.dailyMb()),r.plan.daily ? "Daily limit" : "Daily budget"));
        u.add(content,numbers,8);

        if (r.plan.daily && b.daysLeft > 1)
            notice("Tomorrow","Resets at midnight IST",Budget.data(b.tomorrowMb()),false);
        else if (empty) notice("No data left","The plan allowance is used up.",null,true);
        else if (b.daysLeft == 1) notice("Last day","This plan ends at midnight IST.",null,false);
        else notice("Tomorrow","If you stop now",Budget.mb(b.tomorrowMb()),false);

        LinearLayout plan = u.column();
        plan.setPadding(u.dp(19),u.dp(8),u.dp(19),u.dp(18));
        plan.setBackground(u.shape(u.card,24));
        LinearLayout heading = u.row();
        u.stretch(heading,u.text(r.plan.daily ? "Vi · Daily data" : "Vi · Total data",17,u.ink,650));
        TextView edit = u.center("Edit plan",14,u.accent,600);
        edit.setMinHeight(u.dp(48));
        edit.setCompoundDrawables(u.drawable(R.drawable.ic_edit,u.accent,16),null,null,null);
        edit.setCompoundDrawablePadding(u.dp(6));
        edit.setPadding(u.dp(8),0,0,0);
        u.clickable(edit,Color.TRANSPARENT,16,() -> editPlan(null));
        heading.addView(edit);
        u.add(plan,heading,0);
        LinearLayout reserve = u.row();
        reserve.addView(u.text(Budget.data(b.planLeftMb()),23,u.ink,650));
        u.stretch(reserve,u.text("  left of " + Budget.data(r.plan.totalMb) +
                (r.plan.daily ? " today" : ""),14,u.muted,400));
        u.add(plan,reserve,6);
        LinearLayout bar = u.row();
        bar.setWeightSum(1f);
        bar.setBackground(u.shape(u.track,8));
        View fill = new View(this);
        fill.setBackground(u.shape(u.accent,8));
        bar.addView(fill,new LinearLayout.LayoutParams(0,MATCH_PARENT,
                (float)(b.planLeftMb()/r.plan.totalMb)));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(MATCH_PARENT,u.dp(7));
        barLp.topMargin = u.dp(13);
        plan.addView(bar,barLp);
        LinearLayout dates = u.row();
        u.stretch(dates,u.text("Day " + (r.plan.days - b.daysLeft + 1) + " of " + r.plan.days,13,u.muted,500));
        String format = r.plan.endDate().getYear() == r.now.atZone(Plan.ZONE).getYear() ?
                "d MMM" : "d MMM yyyy";
        TextView end = u.text("Ends " + r.plan.endDate().format(DateTimeFormatter.ofPattern(format,Locale.ENGLISH)),13,u.muted,500);
        end.setGravity(Gravity.END);
        u.stretch(dates,end);
        u.add(plan,dates,11);
        u.add(content,plan,14);
        TextView info = u.center("All SIMs  ·  Updated " + r.time,13,u.muted,500);
        info.setMinHeight(u.dp(48));
        info.setCompoundDrawables(u.drawable(R.drawable.ic_info,u.muted,16),null,null,null);
        info.setCompoundDrawablePadding(u.dp(7));
        u.clickable(info,Color.TRANSPARENT,20,this::about);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT);
        infoLp.topMargin = u.dp(4); infoLp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(info,infoLp);
    }

    private LinearLayout stat(String amount, String label) {
        LinearLayout col = u.column();
        TextView value = u.fit(amount,21,12,u.ink,650);
        value.setGravity(Gravity.CENTER);
        col.addView(value,MATCH_PARENT,u.sp(27));
        u.add(col,u.center(label,14,u.muted,400),3);
        return col;
    }

    private void notice(String title, String sub, String amount, boolean warn) {
        LinearLayout box = u.row();
        box.setPadding(u.dp(17),u.dp(14),u.dp(17),u.dp(14));
        box.setBackground(u.shape(warn ? u.warning : u.tint,20));
        box.addView(u.icon(amount == null ? R.drawable.ic_info : R.drawable.ic_tomorrow,
                warn ? u.amber : u.accent),u.dp(22),u.dp(22));
        LinearLayout column = u.column();
        column.setPadding(u.dp(12),0,u.dp(6),0);
        u.add(column,u.text(title,15,u.ink,600),0);
        u.add(column,u.text(sub,13,u.muted,400),2);
        u.stretch(box,column);
        if (amount != null) {
            TextView next = u.fit(amount,18,11,u.accent,650);
            next.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
            box.addView(next,new LinearLayout.LayoutParams(0,u.sp(26),.89f));
        }
        u.add(content,box,24);
    }

    private void about() {
        new AlertDialog.Builder(this).setTitle("About this estimate")
            .setMessage("Android reports mobile downloads and uploads across all SIMs, excluding Wi-Fi. Data Pace asks for specific dates even if Settings shows the whole month. Records can lag or be incomplete.\n\n"
                    + "If Vi shows a different balance, enter it in Edit plan. Only usage after that point reduces the balance.\n\n"
                    + "Total data is spread across the remaining days, including today. Daily data resets at midnight IST with no carryover.\n\n"
                    + "The widget requests updates every 30 minutes. Tap it to refresh. Your data stays on this phone.")
            .setPositiveButton("Got it",null).show();
    }

    private void message(Reading r) {
        String title, detail, action;
        Runnable click = () -> editPlan(null);
        switch (r.state) {
            case NO_PLAN -> {
                title = "Make your data last";
                detail = "Enter your recharge once. See how much mobile data you can use today and how much you’ll have tomorrow.";
                action = "Set up plan";
            }
            case UPCOMING -> {
                title = "Plan starts soon";
                detail = "Your " + Budget.data(r.plan.totalMb) + (r.plan.daily ? "/day" : "") + " plan starts on " +
                        r.plan.start.format(DateTimeFormatter.ofPattern("d MMM yyyy 'at' HH:mm",Locale.ENGLISH)) + " IST.";
                action = "Edit plan";
            }
            case EXPIRED -> {
                title = "Plan ended";
                detail = "Your plan ended on " + DATE.format(r.plan.endDate()) + ". Update your recharge to start a new budget.";
                action = "Update plan";
            }
            case DENIED -> {
                title = "Allow usage access";
                detail = "In Settings, choose Data Pace and allow usage access. Android grants broad access to usage statistics. Data Pace reads only mobile data totals across all SIMs. Everything stays on your phone.";
                action = "Open usage settings";
                click = this::openUsage;
            }
            default -> {
                title = "Couldn’t read usage";
                detail = "Check Usage access and try again. If Android’s history was reset, enter Vi’s current balance in Edit plan.";
                action = "Try again";
                click = () -> refresh(true);
            }
        }
        LinearLayout body = u.column();
        body.setPadding(u.dp(22),u.dp(32),u.dp(22),u.dp(22));
        body.setBackground(u.shape(u.card,28));
        ImageView meter = u.icon(R.drawable.ic_meter,u.accent);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(u.dp(68),u.dp(68));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        body.addView(meter,lp);
        u.add(body,u.center(title,24,u.ink,650),18);
        TextView copy = u.center(detail,15,u.muted,400);
        copy.setLineSpacing(u.dp(3),1);
        u.add(body,copy,14);
        u.add(body,u.button(action,true,click),26);
        if (r.state == State.DENIED || r.state == State.ERROR)
            u.add(body,u.button("Edit plan",false,() -> editPlan(null)),10);
        u.add(content,body,48);
    }

    private void openUsage() {
        try {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(this,"Search Settings for Usage access, then choose Data Pace.",Toast.LENGTH_LONG).show();
        }
    }

    private void editPlan(Bundle saved) {
        if (editor != null) return;
        editor = new PlanEditor(this,u,Tracker.plan(this),saved,() -> refresh(false),() -> editor=null);
        editor.show();
    }

    private void showAppearance(Integer progress) {
        appearanceDialog = WidgetAppearance.show(this,progress);
        appearanceDialog.setOnDismissListener(d -> appearanceDialog = null);
    }
}
