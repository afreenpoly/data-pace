package in.afreen.datapace;

import java.time.Instant;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.math.RoundingMode;
import java.util.Locale;

/** Pure budget calculation. Never carry a rounded allowance into the next day. */
final class Budget {
    static final long MB = 1_000_000L;
    final int daysLeft;
    private final long openingBytes;
    private final long todayBytes;

    Budget(Plan plan, Instant now, long usedBeforeTodayBytes, long usedTodayBytes) {
        if (plan.stateAt(now) != State.READY || usedBeforeTodayBytes < 0 || usedTodayBytes < 0)
            throw new IllegalArgumentException("Expected an active plan and nonnegative usage");
        daysLeft = plan.daysLeft(now);
        openingBytes = Math.max(0L, plan.totalMb * MB - usedBeforeTodayBytes);
        todayBytes = usedTodayBytes;
    }

    double dailyMb() { return (double) openingBytes / daysLeft / MB; }
    double usedMb() { return (double) todayBytes / MB; }
    double leftTodayMb() { return dailyMb() - usedMb(); }
    double planLeftMb() { return (double) Math.max(0L, openingBytes - todayBytes) / MB; }
    double tomorrowMb() { return daysLeft > 1 ? planLeftMb() / (daysLeft - 1) : 0; }
    boolean empty() { return todayBytes >= openingBytes; }
    boolean overToday() { return leftTodayMb() < 0; }
    String todayAmount() {
        double amount = Math.abs(leftTodayMb());
        return amount > 0 && amount < .005 ? "<0.01" : number(amount);
    }
    double remainingFraction() {
        return openingBytes == 0 ? 0 : Math.max(0, Math.min(1, leftTodayMb() / dailyMb()));
    }

    static String number(double n) {
        DecimalFormat fmt = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.US));
        fmt.setRoundingMode(RoundingMode.HALF_UP);
        return fmt.format(n);
    }
    static String mb(double n) { return number(n) + " MB"; }
    static String data(double n) {
        return n >= 1000 ? number(n / 1000) + " GB" : mb(n);
    }
}
