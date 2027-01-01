package in.afreen.datapace;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** A prepaid plan counts calendar dates in India, even when the phone travels. */
final class Plan {
    static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    static final int MAX_DAYS = 3650;
    // For daily plans the quota applies to each calendar day independently.
    final long totalMb;
    final int days;
    final LocalDateTime start;
    final boolean daily;
    final Instant balanceAt;
    final long balanceMb;
    final long counterBytes; // -1 until Android supplies a reading for balanceAt.

    Plan(long totalMb, int days, LocalDateTime start) {
        this(totalMb, days, start, false);
    }

    Plan(long totalMb, int days, LocalDateTime start, boolean daily) {
        this(totalMb, days, start, daily, null, 0, -1);
    }

    private Plan(long totalMb, int days, LocalDateTime start, boolean daily,
                 Instant balanceAt, long balanceMb, long counterBytes) {
        if (totalMb < 1 || totalMb > 1_000_000 || days < 1 || days > MAX_DAYS)
            throw new IllegalArgumentException("Invalid quota or duration");
        this.totalMb = totalMb;
        this.days = days;
        this.start = Objects.requireNonNull(start);
        this.daily = daily;
        if (balanceAt != null && (stateAt(balanceAt) != State.READY ||
                balanceMb < 0 || balanceMb > totalMb || counterBytes < -1))
            throw new IllegalArgumentException("Invalid balance or measurement time");
        this.balanceAt = balanceAt;
        this.balanceMb = balanceMb;
        this.counterBytes = counterBytes;
    }

    Plan withBalance(long remainingMb, Instant at) {
        return withBalance(remainingMb, at, -1);
    }

    Plan withBalance(long remainingMb, Instant at, long counter) {
        return new Plan(totalMb, days, start, daily, Objects.requireNonNull(at), remainingMb, counter);
    }

    boolean balanceToday(Instant now) {
        return balanceAt != null && !balanceAt.isAfter(now) && !balanceAt.isBefore(todayStart(now));
    }

    // Use one fixed, UTC-aligned counter origin for both samples. Usage before
    // balanceAt cancels out. All actual quota and day boundaries remain in IST.
    Instant counterStart() {
        return balanceAt.truncatedTo(ChronoUnit.DAYS);
    }

    LocalDate endDate() { return start.toLocalDate().plusDays(days - 1L); }
    Instant activation() { return start.atZone(ZONE).toInstant(); }

    State stateAt(Instant now) {
        if (now.isBefore(activation())) return State.UPCOMING;
        return now.atZone(ZONE).toLocalDate().isAfter(endDate()) ? State.EXPIRED : State.READY;
    }

    int daysLeft(Instant now) {
        long count = ChronoUnit.DAYS.between(now.atZone(ZONE).toLocalDate(), endDate()) + 1;
        return (int) Math.max(0L, Math.min(days, count));
    }

    Instant todayStart(Instant now) {
        Instant midnight = now.atZone(ZONE).toLocalDate().atStartOfDay(ZONE).toInstant();
        return activation().isAfter(midnight) ? activation() : midnight;
    }

    String encode() {
        String base = totalMb + "|" + days + "|" + start + (daily ? "|daily" : "|pool");
        return balanceAt == null ? base : base + "|" + balanceMb + "|" + balanceAt + "|" + counterBytes;
    }

    static Plan decode(String raw) {
        String[] v = raw.split("[|]", -1);
        // Version 1.0 saved only the pool size, duration and recharge time.
        if ((v.length != 3 && v.length != 4 && v.length != 7) ||
                (v.length > 3 && !v[3].equals("pool") && !v[3].equals("daily")))
            throw new IllegalArgumentException("Unknown plan format");
        Plan plan = new Plan(Long.parseLong(v[0]), Integer.parseInt(v[1]),
                LocalDateTime.parse(v[2]), v.length > 3 && v[3].equals("daily"));
        return v.length == 7 ? plan.withBalance(Long.parseLong(v[4]),
                Instant.parse(v[5]), Long.parseLong(v[6])) : plan;
    }
}
