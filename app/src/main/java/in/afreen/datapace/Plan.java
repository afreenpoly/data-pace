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
    final long totalMb;
    final int days;
    final LocalDateTime start;

    Plan(long totalMb, int days, LocalDateTime start) {
        if (totalMb < 1 || totalMb > 1_000_000 || days < 1 || days > 3650)
            throw new IllegalArgumentException("Invalid quota or duration");
        this.totalMb = totalMb;
        this.days = days;
        this.start = Objects.requireNonNull(start);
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

    String encode() { return totalMb + "|" + days + "|" + start; }
    static Plan decode(String raw) {
        String[] v = raw.split("[|]");
        return new Plan(Long.parseLong(v[0]), Integer.parseInt(v[1]), LocalDateTime.parse(v[2]));
    }
}
