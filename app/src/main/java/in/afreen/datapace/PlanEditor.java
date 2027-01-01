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
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

final class PlanEditor {
    private final Activity host;
    private final Ui u;
    private final Dialog dialog;
    private final EditText total, days, left;
    private final TextView save, preview, date, time, endDate, wholePlan, perDay, quotaLabel, balanceHint;
    private final CheckBox keep;
    private final Plan original;
    private boolean daily;
    private String otherQuota = "", otherBalance = "";
    private LocalDate start;
    private LocalTime clock;

    PlanEditor(Activity host, Ui u, Plan plan, Bundle restored, Runnable saved, Runnable closed) {
        this.host = host;
        this.u = u;
        original = plan;
        boolean renew = plan != null && plan.stateAt(Instant.now()) == State.EXPIRED;
        start = plan == null || renew ? LocalDate.now(Plan.ZONE) : plan.start.toLocalDate();
        clock = plan == null || renew ? LocalTime.MIDNIGHT : plan.start.toLocalTime();
        daily = plan != null && plan.daily;
        String gb = plan == null ? "" : PlanInput.gb(plan.totalMb);
        String balance = "";
        String duration = plan == null ? "84" : String.valueOf(plan.days);
        if (restored != null) {
            daily = restored.getBoolean("daily",daily);
            gb = restored.getString("quotaGb",gb);
            balance = restored.getString("balance","");
            otherQuota = restored.getString("otherQuota","");
            otherBalance = restored.getString("otherBalance","");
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
        u.add(form,u.text("Vi  ·  1 GB = 1,000 MB",14,u.muted,400),5);
        wholePlan = u.button("Total data",false,() -> switchMode(false));
        perDay = u.button("Per day",false,() -> switchMode(true));
        u.add(form,pair(wholePlan,perDay),16);
        LinearLayout quota = u.column(), validity = u.column();
        quotaLabel = u.text("",14,u.ink,550);
        total = input(quota,quotaLabel,gb,true);
        days = input(validity,u.text("Validity (days)",14,u.ink,550),duration,false);
        u.add(form,pair(quota,validity),0);
        u.add(form,u.text("Recharge date and time (IST)",14,u.ink,550),16);
        LinearLayout when = u.row();
        date = u.button("",false,this::chooseDate);
        time = u.button("",false,this::chooseTime);
        u.stretch(when,date);
        when.addView(new View(host),u.dp(8),1);
        when.addView(time,WRAP_CONTENT,WRAP_CONTENT);
        u.add(form,when,8);
        endDate = u.button("",false,this::chooseEndDate);
        u.add(form,endDate,8);
        left = input(form,u.text("Data left now (GB) · Optional",14,u.ink,550),balance,true);
        balanceHint = u.text("",13,u.muted,400);
        u.add(form,balanceHint,6);
        keep = new CheckBox(host);
        keep.setTextColor(u.ink);
        keep.setTextSize(14);
        keep.setMinHeight(u.dp(48));
        keep.setChecked(restored == null || restored.getBoolean("keep",true));
        if (plan != null && plan.balanceAt != null) {
            String stamp = DateTimeFormatter.ofPattern("d MMM, HH:mm",Locale.ENGLISH)
                    .withZone(Plan.ZONE).format(plan.balanceAt);
            keep.setText(host.getString(R.string.plan_keep,PlanInput.gb(plan.balanceMb),stamp));
        }
        u.add(form,keep,4);
        preview = u.text("",14,u.accent,500);
        preview.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        u.add(form,preview,16);
        save = u.button("Save plan",true,() -> {
            Plan candidate = validate(Tracker.plan(host));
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
        left.addTextChangedListener(update);
        keep.setOnCheckedChangeListener((button,checked) -> refresh());
        showMode();
        refresh();
    }

    private LinearLayout pair(View first, View second) {
        LinearLayout row = u.row();
        row.setGravity(Gravity.BOTTOM);
        u.stretch(row,first);
        row.addView(new View(host),u.dp(10),1);
        u.stretch(row,second);
        return row;
    }

    private void switchMode(boolean selected) {
        if (daily == selected) return;
        daily = selected;
        String quota = total.getText().toString(), balance = left.getText().toString();
        total.setText(otherQuota);
        left.setText(otherBalance);
        otherQuota = quota;
        otherBalance = balance;
        showMode();
        refresh();
    }

    private void showMode() {
        styleChoice(wholePlan,!daily);
        styleChoice(perDay,daily);
        quotaLabel.setText(daily ? "GB per day" : "Total GB");
        total.setHint(daily ? "e.g. 1.5" : "e.g. 7");
        left.setHint(daily ? "e.g. 0.8" : "e.g. 5.6");
    }

    private void styleChoice(TextView choice, boolean selected) {
        choice.setSelected(selected);
        choice.setTextColor(selected ? u.onAccent : u.accent);
        u.clickable(choice,selected ? u.accent : u.tint,26,() -> switchMode(choice == perDay));
    }

    private EditText input(LinearLayout form, TextView name, String value, boolean decimal) {
        u.add(form,name,16);
        EditText field = new EditText(host);
        field.setId(View.generateViewId());
        name.setLabelFor(field.getId());
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_NUMBER | (decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        field.setSelectAllOnFocus(true);
        field.setMinHeight(u.dp(48));
        field.setTextColor(u.ink);
        field.setTextSize(18);
        field.setHintTextColor(u.muted);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(decimal ? 10 : 4)});
        field.setText(value);
        field.setBackground(u.shape(u.bg,14));
        field.setPadding(u.dp(14),u.dp(8),u.dp(14),u.dp(8));
        u.add(form,field,6);
        return field;
    }
    private Plan validate(Plan previous) {
        try {
            return PlanInput.parse(total.getText().toString(),days.getText().toString(),
                    start.atTime(clock),daily,left.getText().toString(),Instant.now(),previous,keep.isChecked());
        } catch (IllegalArgumentException badInput) {
            preview.setText(badInput.getMessage());
            return null;
        }
    }
    private void refresh() {
        date.setText(MainActivity.DATE.format(start));
        time.setText(clock.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)));
        LocalDate last = PlanInput.endDate(start,days.getText().toString());
        endDate.setText(last == null ? host.getString(R.string.choose_end_date)
                : host.getString(R.string.plan_end_date,MainActivity.DATE.format(last)));
        boolean canKeep = PlanInput.canKeep(original,start.atTime(clock),daily,Instant.now());
        boolean updating = left.length() != 0;
        keep.setVisibility(canKeep && !updating ? View.VISIBLE : View.GONE);
        if (canKeep && !updating) {
            balanceHint.setText(keep.isChecked() ? "Enter a new balance to replace the saved one."
                    : "The saved balance will be cleared. Android usage will be used instead.");
        } else {
            balanceHint.setText(daily ? "Enter what’s left today. Your full limit resets at midnight IST."
                    : "Already using this pack? Enter Vi’s balance to count only new usage from now.");
        }
        Plan p = validate(original);
        save.setEnabled(p != null);
        save.setAlpha(p == null ? .4f : 1);
        preview.setTextColor(p != null ? u.accent : total.length() == 0 ? u.muted : u.amber);
        if (p == null) return;
        String end = MainActivity.DATE.format(p.endDate());
        if (daily) preview.setText(host.getString(R.string.plan_daily_summary,PlanInput.gb(p.totalMb),end));
        else if (updating) preview.setText(host.getString(R.string.plan_today_summary,
                Budget.mb((double)p.balanceMb / p.daysLeft(p.balanceAt)),end));
        else if (p.balanceAt != null) preview.setText(host.getString(R.string.plan_saved_summary,end));
        else preview.setText(host.getString(R.string.plan_summary,Budget.mb((double)p.totalMb / p.days),end));
    }
    private void chooseDate() {
        new DatePickerDialog(host,(picker,year,month,day) -> {
            start = LocalDate.of(year,month+1,day);
            refresh();
        },start.getYear(),start.getMonthValue()-1,start.getDayOfMonth()).show();
    }
    private void chooseEndDate() {
        LocalDate last = PlanInput.endDate(start,days.getText().toString());
        if (last == null) last = start;
        DatePickerDialog picker = new DatePickerDialog(host,(view,year,month,day) -> {
            int count = PlanInput.validityDays(start,LocalDate.of(year,month+1,day));
            days.setText(String.valueOf(count));
        },last.getYear(),last.getMonthValue()-1,last.getDayOfMonth());
        // DatePicker interprets bounds in the device zone, even when travelling outside India.
        ZoneId zone = ZoneId.systemDefault();
        picker.getDatePicker().setMinDate(start.atStartOfDay(zone).toInstant().toEpochMilli());
        picker.getDatePicker().setMaxDate(start.plusDays(Plan.MAX_DAYS-1L)
                .atStartOfDay(zone).toInstant().toEpochMilli());
        picker.show();
    }
    private void chooseTime() {
        new TimePickerDialog(host,(picker,h,m) -> {
            clock = LocalTime.of(h,m);
            refresh();
        },clock.getHour(),clock.getMinute(),true).show();
    }
    void saveState(Bundle b) {
        b.putBoolean("editing",true);
        b.putBoolean("daily",daily);
        b.putBoolean("keep",keep.isChecked());
        b.putString("quotaGb",total.getText().toString());
        b.putString("balance",left.getText().toString());
        b.putString("otherQuota",otherQuota);
        b.putString("otherBalance",otherBalance);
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
