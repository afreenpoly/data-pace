package in.afreen.datapace;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

final class PlanEditor {
    private final Activity host;
    private final Ui u;
    private final Dialog dialog;
    private final EditText total, days;
    private final TextView save, preview, date, time;
    private LocalDate start;
    private LocalTime clock;

    PlanEditor(Activity host, Ui u, Plan plan, Bundle restored, Runnable saved, Runnable closed) {
        this.host = host;
        this.u = u;
        boolean renew = plan != null && plan.stateAt(Instant.now()) == State.EXPIRED;
        start = plan == null || renew ? LocalDate.now(Plan.ZONE) : plan.start.toLocalDate();
        clock = plan == null || renew ? LocalTime.MIDNIGHT : plan.start.toLocalTime();
        String mb = plan == null ? "6000" : String.valueOf(plan.totalMb);
        String duration = plan == null ? "84" : String.valueOf(plan.days);
        if (restored != null) {
            mb = restored.getString("total",mb);
            duration = restored.getString("duration",duration);
            clock = LocalTime.parse(restored.getString("clock",clock.toString()));
            start = LocalDate.parse(restored.getString("start",start.toString()));
        }
        dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setOnDismissListener(d -> closed.run());
        ScrollView scroller = new ScrollView(host);
        LinearLayout form = u.column();
        form.setFocusableInTouchMode(true);
        form.setPadding(u.dp(22),u.dp(22),u.dp(22),u.dp(16));
        scroller.addView(form);
        dialog.setContentView(scroller);
        u.add(form,u.text(plan == null ? "Set up plan" : renew ? "New recharge" : "Edit plan",23,u.ink,650),0);
        u.add(form,u.text("Airtel  ·  1 GB = 1,000 MB",14,u.muted,400),5);
        total = input(form,"Total data (MB)",mb,7);
        LinearLayout presets = u.row();
        u.stretch(presets,u.button("6 GB",false,() -> total.setText(String.valueOf(6000))));
        presets.addView(new View(host),u.dp(10),1);
        u.stretch(presets,u.button("7 GB",false,() -> total.setText(String.valueOf(7000))));
        u.add(form,presets,8);
        u.add(form,u.text("Include bonus data only if it expires with your plan.",13,u.muted,400),8);
        days = input(form,"Validity (days)",duration,4);
        u.add(form,u.text("Recharge date and time (IST)",14,u.ink,550),16);
        LinearLayout when = u.row();
        date = u.button("",false,this::chooseDate);
        time = u.button("",false,this::chooseTime);
        u.stretch(when,date);
        when.addView(new View(host),u.dp(8),1);
        when.addView(time,WRAP_CONTENT,WRAP_CONTENT);
        u.add(form,when,8);
        preview = u.text("",14,u.accent,500);
        preview.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.add(form,preview,16);
        save = u.button("Save plan",true,() -> {
            Plan candidate = parse();
            if (candidate == null) return;
            Tracker.save(host,candidate);
            dismiss();
            saved.run();
        });
        u.add(form,save,20);
        TextView cancel = u.center("Cancel",15,u.muted,550);
        cancel.setMinHeight(u.dp(48));
        u.clickable(cancel,Color.TRANSPARENT,24,this::dismiss);
        u.add(form,cancel,2);
        TextWatcher update = new TextWatcher() {
            @Override public void afterTextChanged(Editable s) { refresh(); }
            @Override public void beforeTextChanged(CharSequence s,int a,int b,int c) { }
            @Override public void onTextChanged(CharSequence s,int a,int b,int c) { }
        };
        total.addTextChangedListener(update);
        days.addTextChangedListener(update);
        refresh();
    }

    private EditText input(LinearLayout form, String label, String value, int length) {
        TextView name = u.text(label,14,u.ink,550);
        u.add(form,name,16);
        EditText field = new EditText(host);
        field.setId(View.generateViewId());
        name.setLabelFor(field.getId());
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setSelectAllOnFocus(true);
        field.setMinHeight(u.dp(48));
        field.setTextColor(u.ink);
        field.setTextSize(18);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(length)});
        field.setText(value);
        field.setBackground(u.shape(u.bg,14));
        field.setPadding(u.dp(14),u.dp(8),u.dp(14),u.dp(8));
        u.add(form,field,6);
        return field;
    }
    private Plan parse() {
        try {
            return new Plan(Long.parseLong(total.getText().toString()),
                    Integer.parseInt(days.getText().toString()),start.atTime(clock));
        } catch (IllegalArgumentException badInput) { return null; }
    }
    private void refresh() {
        date.setText(MainActivity.DATE.format(start));
        time.setText(clock.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)));
        Plan p = parse();
        save.setEnabled(p != null);
        save.setAlpha(p == null ? .4f : 1);
        preview.setTextColor(p == null ? u.amber : u.accent);
        if (p == null) preview.setText(R.string.invalid_plan);
        else preview.setText(host.getString(R.string.plan_summary, Budget.mb((double)p.totalMb / p.days),
                MainActivity.DATE.format(p.endDate())));
    }
    private void chooseDate() {
        new DatePickerDialog(host,(picker,year,month,day) -> {
            start = LocalDate.of(year,month+1,day);
            refresh();
        },start.getYear(),start.getMonthValue()-1,start.getDayOfMonth()).show();
    }
    private void chooseTime() {
        new TimePickerDialog(host,(picker,h,m) -> {
            clock = LocalTime.of(h,m);
            refresh();
        },clock.getHour(),clock.getMinute(),true).show();
    }
    void saveState(Bundle b) {
        b.putBoolean("editing",true);
        b.putString("total",total.getText().toString());
        b.putString("duration",days.getText().toString());
        b.putString("start",start.toString());
        b.putString("clock",clock.toString());
    }
    void show() {
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(u.shape(u.card,28));
        window.setGravity(Gravity.CENTER);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        int width = Math.min(430,host.getResources().getConfiguration().screenWidthDp-32);
        window.setLayout(u.dp(width),WRAP_CONTENT);
    }
    void dismiss() { dialog.dismiss(); }
}
