package in.afreen.datapace;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** GB in the editor, whole decimal MB in saved plans. */
final class PlanInput {
    static String gb(long mb) {
        return BigDecimal.valueOf(mb, 3).stripTrailingZeros().toPlainString();
    }

    private static long mb(String input) {
        String value = input.replace(',', '.');
        if (!value.matches("([0-9]{1,4}(\\.[0-9]{0,3})?|\\.[0-9]{1,3})"))
            throw new IllegalArgumentException("Use up to 3 decimal places in GB.");
        return new BigDecimal(value).movePointRight(3).longValueExact();
    }

    static int validityDays(LocalDate start, LocalDate end) {
        long count = ChronoUnit.DAYS.between(start, end) + 1;
        if (count < 1 || count > Plan.MAX_DAYS)
            throw new IllegalArgumentException("Enter 1 to 3,650 days.");
        return (int) count;
    }

    static LocalDate endDate(LocalDate start, String duration) {
        if (!duration.matches("[0-9]{1,4}")) return null;
        int days = Integer.parseInt(duration);
        return days >= 1 && days <= Plan.MAX_DAYS ? start.plusDays(days - 1L) : null;
    }

    static boolean canKeep(Plan previous, LocalDateTime start, boolean daily, Instant now) {
        return previous != null && previous.balanceAt != null && previous.start.equals(start)
                && daily == previous.daily && (!daily || previous.balanceToday(now));
    }

    static Plan parse(String quota, String duration, LocalDateTime start, boolean daily,
                      String left, Instant now, Plan previous, boolean keep) {
        if (quota.isEmpty()) throw new IllegalArgumentException(
                daily ? "Enter your daily data limit." : "Enter your total plan data.");
        long total = mb(quota);
        if (total < 1 || total > 1_000_000)
            throw new IllegalArgumentException("Enter 0.001 to 1,000 GB.");
        if (endDate(start.toLocalDate(), duration) == null)
            throw new IllegalArgumentException("Enter 1 to 3,650 days.");
        Plan plan = new Plan(total, Integer.parseInt(duration), start, daily);
        if (!left.isEmpty()) {
            if (plan.stateAt(now) != State.READY)
                throw new IllegalArgumentException("A current balance needs an active recharge. Check the dates.");
            long balance = mb(left);
            if (balance > total) throw new IllegalArgumentException(daily
                    ? "Data left can’t exceed your daily limit." : "Data left can’t exceed your total data.");
            return plan.withBalance(balance, now);
        }
        if (keep && canKeep(previous, start, daily, now)) {
            if (total < previous.balanceMb || plan.stateAt(previous.balanceAt) != State.READY)
                throw new IllegalArgumentException("Enter a new balance or uncheck the saved one.");
            return plan.withBalance(previous.balanceMb, previous.balanceAt, previous.counterBytes);
        }
        return plan;
    }
}
