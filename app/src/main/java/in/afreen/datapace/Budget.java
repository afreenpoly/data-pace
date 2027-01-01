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
    private final boolean daily;
    private final long openingBytes;
    private final long todayBytes;

    // With a manual balance, the usage arguments count only bytes since that entry.
    Budget(Plan plan, Instant now, long usedBeforeTodayBytes, long usedTodayBytes) {
        if (plan.stateAt(now) != State.READY || usedBeforeTodayBytes < 0 || usedTodayBytes < 0 ||
                (plan.balanceAt != null && now.isBefore(plan.balanceAt)))
            throw new IllegalArgumentException("Expected an active plan and nonnegative usage");
        daysLeft = plan.daysLeft(now);
        daily = plan.daily;
        if (daily) {
            openingBytes = plan.totalMb * MB;
            long alreadyUsed = plan.balanceToday(now) ? (plan.totalMb - plan.balanceMb) * MB : 0;
            todayBytes = Math.addExact(alreadyUsed, usedTodayBytes);
        } else {
            long poolMb = plan.balanceAt == null ? plan.totalMb : plan.balanceMb;
            openingBytes = Math.max(0L, poolMb * MB - usedBeforeTodayBytes);
            todayBytes = usedTodayBytes;
        }
    }

    double dailyMb() { return (double) openingBytes / (daily ? 1 : daysLeft) / MB; }
    double usedMb() { return (double) todayBytes / MB; }
    double leftTodayMb() { return dailyMb() - usedMb(); }
    double planLeftMb() { return (double) Math.max(0L, openingBytes - todayBytes) / MB; }
    double tomorrowMb() {
        if (daysLeft == 1) return 0;
        return daily ? dailyMb() : planLeftMb() / (daysLeft - 1);
    }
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
