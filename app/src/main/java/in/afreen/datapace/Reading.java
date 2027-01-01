package in.afreen.datapace;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.ToLongBiFunction;

final class Reading {
    private static final DateTimeFormatter CLOCK =
            DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH).withZone(Plan.ZONE);
    final State state;
    final Plan plan;
    final Budget budget;
    final String time;
    final Instant now;

    static Reading read(Plan plan, Instant now, BooleanSupplier allowed,
                        ToLongBiFunction<Instant, Instant> mobileBytes) {
        if (plan == null) return new Reading(State.NO_PLAN, null, null, now);
        State state = plan.stateAt(now);
        if (state != State.READY) return new Reading(state, plan, null, now);
        try {
            if (!allowed.getAsBoolean()) return new Reading(State.DENIED, plan, null, now);
            Instant day = plan.todayStart(now);
            if (plan.balanceAt != null && now.isBefore(plan.balanceAt))
                return new Reading(State.ERROR, plan, null, now);
            boolean sameDay = plan.balanceToday(now);
            Plan measured = plan;
            long total, today;
            if (plan.balanceAt != null && (!plan.daily || sameDay)) {
                // Pin the counter at the entered time, even if access came later.
                // Querying from the exact entry time can count an overlapping
                // Android bucket again after the user already accounted for it.
                Instant start = plan.counterStart();
                long baseline = plan.counterBytes;
                if (baseline < 0) {
                    baseline = mobileBytes.applyAsLong(start, plan.balanceAt);
                    if (baseline < 0) return new Reading(State.ERROR, plan, null, now);
                    measured = plan.withBalance(plan.balanceMb, plan.balanceAt, baseline);
                }
                long current = plan.balanceAt.equals(now) ? baseline : mobileBytes.applyAsLong(start, now);
                if (current < baseline) return new Reading(State.ERROR, plan, null, now);
                total = current - baseline;
                // A bucket straddling midnight can attribute more to today than
                // has been consumed since a late-night balance correction.
                today = sameDay ? total : Math.min(total, mobileBytes.applyAsLong(day, now));
            } else {
                Instant start = plan.daily ? day : plan.activation();
                total = mobileBytes.applyAsLong(start, now);
                today = start.equals(day) ? total : mobileBytes.applyAsLong(day, now);
            }
            // Usage Access may be revoked while the system is answering a query.
            if (!allowed.getAsBoolean()) return new Reading(State.DENIED, plan, null, now);
            if (today < 0 || total < today) return new Reading(State.ERROR, plan, null, now);
            return new Reading(State.READY, measured, new Budget(measured, now, total - today, today), now);
        } catch (SecurityException denied) {
            return new Reading(State.DENIED, plan, null, now);
        } catch (RuntimeException unavailable) {
            return new Reading(State.ERROR, plan, null, now);
        }
    }

    Reading(State state, Plan plan, Budget budget, Instant now) {
        this.state = state;
        this.plan = plan;
        this.budget = budget;
        this.time = CLOCK.format(now);
        this.now = now;
    }
}
