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
            long today = mobileBytes.applyAsLong(day, now);
            // Subtract today's bytes from the total, so a bucket crossing midnight
            // cannot be counted in both the opening balance and today's spending.
            long total = day.equals(plan.activation()) ? today
                    : mobileBytes.applyAsLong(plan.activation(), now);
            // Usage Access may be revoked while the system is answering a query.
            if (!allowed.getAsBoolean()) return new Reading(State.DENIED, plan, null, now);
            if (today < 0 || total < today) return new Reading(State.ERROR, plan, null, now);
            return new Reading(State.READY, plan, new Budget(plan, now, total - today, today), now);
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
