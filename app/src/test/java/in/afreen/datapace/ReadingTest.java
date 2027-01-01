package in.afreen.datapace;

import static org.junit.Assert.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToLongBiFunction;

import org.junit.Test;

public class ReadingTest {
    private static final Plan PLAN = new Plan(7000, 84, LocalDateTime.of(2027, 1, 1, 12, 30));
    private static final Instant AFTERNOON = Instant.parse("2027-01-01T09:00:00Z");
    private static final Instant MIDNIGHT = Instant.parse("2027-01-01T18:30:00Z");
    private static final ToLongBiFunction<Instant, Instant> NO_QUERY = (start, end) -> {
        throw new AssertionError("Unexpected usage query");
    };

    @Test public void inactivePlansNeverRequestUsage() {
        assertEquals(State.NO_PLAN, Reading.read(null, AFTERNOON, () -> false, NO_QUERY).state);
        assertEquals(State.UPCOMING, Reading.read(PLAN, PLAN.activation().minusMillis(1),
                () -> true, NO_QUERY).state);
        assertEquals(State.EXPIRED, Reading.read(PLAN, MIDNIGHT.plusSeconds(83 * 86400),
                () -> true, NO_QUERY).state);
    }

    @Test public void firstDayQueriesOnlyFromActivationOnce() {
        AtomicInteger calls = new AtomicInteger();
        Reading r = Reading.read(PLAN, AFTERNOON, () -> true, (start, end) -> {
            calls.incrementAndGet();
            assertEquals(Instant.parse("2027-01-01T07:00:00Z"), start);
            assertEquals(AFTERNOON, end);
            return 50 * Budget.MB;
        });
        assertEquals(1, calls.get());
        assertEquals("14:30", r.time);
        assertEquals("33.33", r.budget.todayAmount());
        assertEquals("83.73 MB", Budget.mb(r.budget.tomorrowMb()));
    }

    @Test public void nextDaySubtractsTodayOnlyOnceAndKeepsBytePrecision() {
        Instant now = MIDNIGHT.plusSeconds(600);
        Reading r = Reading.read(PLAN, now, () -> true, (start, end) -> {
            assertEquals(now, end);
            if (start.equals(MIDNIGHT)) return 5 * Budget.MB;
            assertEquals(PLAN.activation(), start);
            return 55 * Budget.MB + 1;
        });
        assertEquals("00:10", r.time);
        assertEquals(6949.999999 / 83, r.budget.dailyMb(), 1e-9);
        assertEquals(6949.999999 / 83 - 5, r.budget.leftTodayMb(), 1e-9);
        assertEquals(6944.999999, r.budget.planLeftMb(), 1e-9);
    }

    @Test public void denialGrantAndRevocationDoNotReusePreviousTotals() {
        AtomicBoolean access = new AtomicBoolean(false);
        assertEquals(State.DENIED, Reading.read(PLAN, AFTERNOON, access::get, NO_QUERY).state);
        access.set(true);
        assertEquals(State.READY, Reading.read(PLAN, AFTERNOON, access::get, (s, e) -> 0).state);
        Reading revoked = Reading.read(PLAN, AFTERNOON, access::get, (s, e) -> {
            access.set(false);
            return 42 * Budget.MB;
        });
        assertEquals(State.DENIED, revoked.state);
        assertNull(revoked.budget);
        assertEquals(State.DENIED, Reading.read(PLAN, AFTERNOON, access::get, NO_QUERY).state);
        Reading blocked = Reading.read(PLAN, AFTERNOON, () -> true, (s, e) -> {
            throw new SecurityException();
        });
        assertEquals(State.DENIED, blocked.state);
        assertNull(blocked.budget);
    }

    @Test public void missingNegativeOrConflictingStatsAreUnavailable() {
        assertUnavailable((s, e) -> { throw new IllegalStateException(); });
        assertUnavailable((s, e) -> -1);
        assertUnavailable((s, e) -> s.equals(MIDNIGHT) ? 100 : 99);
    }

    private static void assertUnavailable(ToLongBiFunction<Instant, Instant> stats) {
        Reading r = Reading.read(PLAN, MIDNIGHT.plusSeconds(1200), () -> true, stats);
        assertEquals(State.ERROR, r.state);
        assertNull(r.budget);
    }

    @Test public void exhaustedPlanPreservesFinalDayOverageEvenBelowDisplayPrecision() {
        Plan oneDay = new Plan(10, 1, PLAN.start);
        Budget exact = new Budget(oneDay, AFTERNOON, 0, 10 * Budget.MB);
        assertTrue(exact.empty());
        assertFalse(exact.overToday());
        assertEquals("0", exact.todayAmount());
        Budget over = new Budget(oneDay, AFTERNOON, 0, 12 * Budget.MB);
        assertTrue(over.empty());
        assertTrue(over.overToday());
        assertEquals("2", over.todayAmount());
        Budget small = new Budget(oneDay, AFTERNOON, 0, 10 * Budget.MB + 1);
        assertTrue(small.overToday());
        assertEquals("<0.01", small.todayAmount());
    }
}
