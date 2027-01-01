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

    @Test public void midCycleBalanceKeepsExpiryAndCountsOnlyNewUsageAcrossRefreshAndMidnight() {
        Instant entry = AFTERNOON.plusSeconds(14 * 86400L);
        Plan pending = PLAN.withBalance(5600, entry);
        long counter = 300 * Budget.MB;
        AtomicInteger calls = new AtomicInteger();
        Reading saved = Reading.read(pending, entry, () -> true, (start, end) -> {
            assertEquals(pending.counterStart(), start);
            assertEquals(entry, end);
            calls.incrementAndGet();
            return counter;
        });
        assertEquals(1, calls.get());
        assertNotSame(pending, saved.plan);
        assertEquals(PLAN.endDate(), saved.plan.endDate());
        assertEquals(70, saved.budget.daysLeft);
        assertEquals(80, saved.budget.dailyMb(), 0);
        assertEquals(5600, saved.budget.planLeftMb(), 0);
        assertEquals(0, saved.budget.usedMb(), 0);

        Plan measured = Plan.decode(saved.plan.encode());
        Instant later = entry.plusSeconds(3600);
        Reading evening = Reading.read(measured, later, () -> true, (start, end) -> {
            assertEquals(pending.counterStart(), start);
            assertEquals(later, end);
            return counter + 30 * Budget.MB;
        });
        assertSame(measured, evening.plan);
        assertEquals(50, evening.budget.leftTodayMb(), 0);
        assertEquals(5570, evening.budget.planLeftMb(), 0);

        Instant next = entry.plusSeconds(86400);
        Reading tomorrow = Reading.read(measured, next, () -> true, (start, end) -> {
            assertEquals(next, end);
            if (start.equals(measured.todayStart(next))) return 10 * Budget.MB;
            assertEquals(measured.counterStart(), start);
            return counter + 40 * Budget.MB;
        });
        assertFalse(measured.balanceToday(next));
        assertEquals(evening.budget.tomorrowMb(), tomorrow.budget.dailyMb(), 1e-9);
        assertEquals(5570.0 / 69 - 10, tomorrow.budget.leftTodayMb(), 1e-9);
        assertEquals(5560, tomorrow.budget.planLeftMb(), 0);
    }

    @Test public void delayedUsageAccessReconstructsTheCounterAtTheEnteredTime() {
        Plan plan = Plan.decode(PLAN.withBalance(5600, AFTERNOON).encode());
        Reading denied = Reading.read(plan, AFTERNOON, () -> false, NO_QUERY);
        assertEquals(State.DENIED, denied.state);
        assertEquals(-1, denied.plan.counterBytes);
        Instant now = AFTERNOON.plusSeconds(3 * 86400L);
        Reading later = Reading.read(plan, now, () -> true, (start, end) -> {
            if (start.equals(plan.todayStart(now))) return 10 * Budget.MB;
            assertEquals(plan.counterStart(), start);
            if (end.equals(AFTERNOON)) return 420 * Budget.MB;
            assertEquals(now, end);
            return 630 * Budget.MB;
        });
        assertEquals(420 * Budget.MB, later.plan.counterBytes);
        assertEquals(5390, later.budget.planLeftMb(), 0);
        assertEquals(5400.0 / 81, later.budget.dailyMb(), 1e-9);
        assertEquals(10, later.budget.usedMb(), 0);
    }

    @Test public void inconsistentOrRevokedBalanceReadDoesNotSaveANewCounter() {
        Plan plan = PLAN.withBalance(5600, AFTERNOON);
        Instant now = AFTERNOON.plusSeconds(60);
        Reading reset = Reading.read(plan, now, () -> true, (s,e) -> e.equals(now) ? 5 : 50);
        assertEquals(State.ERROR, reset.state);
        assertSame(plan, reset.plan);
        assertNull(reset.budget);
        AtomicBoolean access = new AtomicBoolean(true);
        Reading revoked = Reading.read(plan, now, access::get, (s,e) -> {
            access.set(false);
            return 42;
        });
        assertEquals(State.DENIED, revoked.state);
        assertSame(plan, revoked.plan);
        assertEquals(State.ERROR, Reading.read(plan, AFTERNOON.minusMillis(1),
                () -> true, NO_QUERY).state);
    }

    @Test public void lateNightBalanceCapsMidnightOverlapAtActualConsumption() {
        Plan plan = PLAN.withBalance(5600, MIDNIGHT.minusSeconds(30), 900);
        Reading r = Reading.read(plan, MIDNIGHT.plusSeconds(30), () -> true,
                (start, end) -> start.equals(MIDNIGHT) ? 200 : 1000);
        assertEquals(State.READY, r.state);
        assertEquals(100.0 / Budget.MB, r.budget.usedMb(), 0);
        assertEquals(5600 - 100.0 / Budget.MB, r.budget.planLeftMb(), 1e-9);
    }

    @Test public void dailyPlansReadOnlyTodayAndForgetManualBalancesAtMidnight() {
        Plan daily = new Plan(2000, 28, PLAN.start, true);
        Reading first = Reading.read(daily, AFTERNOON, () -> true, (start, end) -> {
            assertEquals(daily.activation(), start);
            return 20 * Budget.MB;
        });
        assertEquals(1980, first.budget.leftTodayMb(), 0);
        Plan adjusted = daily.withBalance(600, AFTERNOON, 50 * Budget.MB);
        Reading evening = Reading.read(adjusted, AFTERNOON.plusSeconds(3600), () -> true,
                (start, end) -> 90 * Budget.MB);
        assertEquals(1440, evening.budget.usedMb(), 0);
        assertEquals(560, evening.budget.leftTodayMb(), 0);
        assertEquals(2000, evening.budget.tomorrowMb(), 0);
        AtomicInteger calls = new AtomicInteger();
        Reading next = Reading.read(adjusted, MIDNIGHT.plusSeconds(600), () -> true, (start, end) -> {
            assertEquals(MIDNIGHT, start);
            calls.incrementAndGet();
            return 5 * Budget.MB;
        });
        assertEquals(1, calls.get());
        assertEquals(5, next.budget.usedMb(), 0);
        assertEquals(1995, next.budget.leftTodayMb(), 0);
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
