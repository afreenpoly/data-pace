package in.afreen.datapace;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.Test;

public class BudgetTest {
    private static final long MB = 1_000_000L;
    private static final double EPS = 1e-9;
    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 1, 10, 30);
    private static final Instant ACTIVATION = Instant.parse("2027-01-01T05:00:00Z");
    private static final Instant SECOND_DAY = Instant.parse("2027-01-01T18:30:00Z");
    private static final Instant EXPIRY = Instant.parse("2027-03-25T18:30:00Z");

    @Test public void activationTimeMattersEvenOnTheRightCalendarDay() {
        Plan plan = new Plan(6000, 84, START);
        assertEquals(State.UPCOMING, plan.stateAt(ACTIVATION.minusMillis(1)));
        assertEquals(84, plan.daysLeft(ACTIVATION.minusSeconds(2 * 86400)));
        assertEquals(State.READY, plan.stateAt(ACTIVATION));
        assertEquals(84, plan.daysLeft(ACTIVATION));
        assertEquals(LocalDate.of(2027, 3, 25), plan.endDate());
    }

    @Test public void savedPlanStartsMeasuringAtActivationThenAtIndianMidnight() {
        Plan plan = Plan.decode(new Plan(7000, 84, START).encode());
        assertEquals(ACTIVATION, plan.todayStart(SECOND_DAY.minusMillis(1)));
        assertEquals(SECOND_DAY, plan.todayStart(SECOND_DAY));
        assertEquals(SECOND_DAY, plan.todayStart(SECOND_DAY.plusSeconds(3600)));
        assertEquals(7000, plan.totalMb);
        assertEquals(84, plan.days);
    }

    @Test public void oldSavedPoolAndNewDailyBalanceRoundTripWithoutChangingTheRecharge() {
        Plan old = Plan.decode("7000|84|2027-01-01T10:30");
        assertFalse(old.daily);
        assertNull(old.balanceAt);
        assertEquals(ACTIVATION, old.activation());
        assertEquals(84, old.days);

        Instant when = SECOND_DAY.plusMillis(1234);
        Plan daily = Plan.decode(new Plan(1500, 84, START, true)
                .withBalance(570, when, 123456789L).encode());
        assertTrue(daily.daily);
        assertEquals(1500, daily.totalMb);
        assertEquals(old.start, daily.start);
        assertEquals(old.endDate(), daily.endDate());
        assertEquals(when, daily.balanceAt);
        assertEquals(570, daily.balanceMb);
        assertEquals(123456789L, daily.counterBytes);
    }

    @Test public void dailyPlanResetsAtMidnightRegardlessOfSavingsOrOveruse() {
        Plan daily = new Plan(1000, 84, START, true);
        Budget first = new Budget(daily, ACTIVATION, 0, 250 * MB);
        assertEquals(1000, first.dailyMb(), EPS);
        assertEquals(750, first.leftTodayMb(), EPS);
        assertEquals(750, first.planLeftMb(), EPS);
        assertEquals(.75, first.remainingFraction(), EPS);
        assertEquals(1000, first.tomorrowMb(), EPS);
        Budget over = new Budget(daily, SECOND_DAY.minusMillis(1), 0, 1100 * MB);
        assertTrue(over.empty());
        assertEquals(-100, over.leftTodayMb(), EPS);
        assertEquals(1000, over.tomorrowMb(), EPS);
        Budget tomorrow = new Budget(daily, SECOND_DAY, 1100 * MB, 0);
        assertEquals(1000, tomorrow.leftTodayMb(), EPS);
        assertEquals(0, new Budget(daily, EXPIRY.minusMillis(1), 0, 1).tomorrowMb(), EPS);
    }

    @Test public void manualBalanceMustBeWithinQuotaAndActiveDates() {
        Plan plan = new Plan(6000, 84, START);
        assertThrows(IllegalArgumentException.class, () -> plan.withBalance(-1, SECOND_DAY));
        assertThrows(IllegalArgumentException.class, () -> plan.withBalance(6001, SECOND_DAY));
        assertThrows(IllegalArgumentException.class, () -> plan.withBalance(10, ACTIVATION.minusMillis(1)));
        assertThrows(IllegalArgumentException.class, () -> plan.withBalance(10, EXPIRY));
        assertThrows(IllegalArgumentException.class, () -> plan.withBalance(10, ACTIVATION, -2));
        assertThrows(IllegalArgumentException.class, () -> Plan.decode("6000|84|2027-01-01T10:30|other"));
        assertThrows(IllegalArgumentException.class, () -> Plan.decode("6000|84|2027-01-01T10:30|pool|1"));
        assertTrue(new Budget(plan.withBalance(0, SECOND_DAY), SECOND_DAY, 0, 0).empty());
    }

    @Test public void sixGigabytesUsesDecimalUnitsAndIncludesToday() {
        Budget budget = new Budget(new Plan(6000, 84, START), ACTIVATION, 0, 0);
        assertEquals(6000.0 / 84, budget.dailyMb(), EPS);
        assertEquals("71.43 MB", Budget.mb(budget.leftTodayMb()));
        assertEquals(1, budget.remainingFraction(), EPS);
        assertEquals(6000, budget.planLeftMb(), EPS);
    }

    @Test public void seventyFiveMbDaySpreadsTheSavedTwentyFiveAcrossEightyThreeDays() {
        Plan plan = new Plan(6300, 84, START);
        Instant lastMoment = SECOND_DAY.minusMillis(1);
        Budget today = new Budget(plan, lastMoment, 0, 50 * MB);
        assertEquals(84, plan.daysLeft(lastMoment));
        assertEquals(75, today.dailyMb(), EPS);
        assertEquals(25, today.leftTodayMb(), EPS);
        assertEquals(1.0 / 3, today.remainingFraction(), EPS);
        assertEquals(6250, today.planLeftMb(), EPS);
        assertEquals(75 + 25.0 / 83, today.tomorrowMb(), EPS);

        Budget next = new Budget(plan, SECOND_DAY, 50 * MB, 0);
        assertEquals(83, plan.daysLeft(SECOND_DAY));
        assertEquals(today.tomorrowMb(), next.dailyMb(), EPS);
        assertEquals("75.3 MB", Budget.mb(next.leftTodayMb()));
        assertEquals(6250, next.planLeftMb(), EPS);
    }

    @Test public void bonusGigabyteChangesTheAllowanceAndTomorrowForecast() {
        Budget day = new Budget(new Plan(7000, 84, START), SECOND_DAY.minusSeconds(1), 0, 50 * MB);
        assertEquals(7000.0 / 84, day.dailyMb(), EPS);
        assertEquals("33.33 MB", Budget.mb(day.leftTodayMb()));
        assertEquals(6950, day.planLeftMb(), EPS);
        assertEquals(6950.0 / 83, day.tomorrowMb(), EPS);
        assertEquals("83.73 MB", Budget.mb(day.tomorrowMb()));
    }

    @Test public void repeatedReadsNeverDeductTheSameBytesTwiceOrShrinkTodaysTarget() {
        Plan plan = new Plan(6300, 84, START);
        Budget first = new Budget(plan, SECOND_DAY, 75 * MB, 10 * MB);
        Budget again = new Budget(plan, SECOND_DAY.plusSeconds(60), 75 * MB, 10 * MB);
        Budget later = new Budget(plan, SECOND_DAY.plusSeconds(120), 75 * MB, 40 * MB);
        assertEquals(65, first.leftTodayMb(), EPS);
        assertEquals(first.leftTodayMb(), again.leftTodayMb(), EPS);
        assertEquals(first.planLeftMb(), again.planLeftMb(), EPS);
        assertEquals(75, later.dailyMb(), EPS);
        assertEquals(35, later.leftTodayMb(), EPS);
        assertEquals(6185, later.planLeftMb(), EPS);
    }

    @Test public void skippedDaysRecalculateFromActualConsumption() {
        Plan plan = new Plan(7000, 84, START);
        Instant dayEleven = Instant.parse("2027-01-11T09:00:00Z");
        Budget budget = new Budget(plan, dayEleven, 600 * MB, 45 * MB);
        assertEquals(74, plan.daysLeft(dayEleven));
        assertEquals(6400.0 / 74, budget.dailyMb(), EPS);
        assertEquals(6400.0 / 74 - 45, budget.leftTodayMb(), EPS);
        assertEquals(6355.0 / 73, budget.tomorrowMb(), EPS);
    }

    @Test public void overspendingReducesTomorrowsBudgetAndKeepsASignedOverage() {
        Budget budget = new Budget(new Plan(6300, 84, START), SECOND_DAY.minusSeconds(1), 0, 100 * MB);
        assertEquals(-25, budget.leftTodayMb(), EPS);
        assertEquals(0, budget.remainingFraction(), EPS);
        assertEquals(6200.0 / 83, budget.tomorrowMb(), EPS);
    }

    @Test public void exhaustedAndOverdrawnPlansNeverShowNegativeReservesOrInvalidFractions() {
        Plan plan = new Plan(6000, 84, START);
        Budget exhausted = new Budget(plan, SECOND_DAY, 6000 * MB, 0);
        assertEquals(0, exhausted.dailyMb(), EPS);
        assertEquals(0, exhausted.remainingFraction(), EPS);
        assertEquals(0, exhausted.tomorrowMb(), EPS);
        Budget overdrawn = new Budget(plan, SECOND_DAY, 6050 * MB, 2 * MB);
        assertEquals(0, overdrawn.planLeftMb(), EPS);
        assertEquals(0, overdrawn.dailyMb(), EPS);
        assertEquals(-2, overdrawn.leftTodayMb(), EPS);
        assertEquals(0, overdrawn.tomorrowMb(), EPS);
    }

    @Test public void finalDayGetsTheEntireBalanceAndExpiresAtIndianMidnight() {
        Plan plan = new Plan(7000, 84, START);
        Instant lastMoment = EXPIRY.minusMillis(1);
        assertEquals(State.READY, plan.stateAt(lastMoment));
        assertEquals(1, plan.daysLeft(lastMoment));
        Budget last = new Budget(plan, lastMoment, 6890 * MB, 45 * MB);
        assertEquals(110, last.dailyMb(), EPS);
        assertEquals(65, last.leftTodayMb(), EPS);
        assertEquals(0, last.tomorrowMb(), EPS);
        assertEquals(State.EXPIRED, plan.stateAt(EXPIRY));
        assertEquals(0, plan.daysLeft(EXPIRY));
        assertEquals(0, plan.daysLeft(EXPIRY.plusSeconds(86400)));
    }

    @Test public void subMegabyteUsageAndRepeatingFractionsAreRoundedOnlyForDisplay() {
        Budget budget = new Budget(new Plan(7000, 84, START), SECOND_DAY, 1, 123_456);
        assertEquals(6999.999999 / 83, budget.dailyMb(), EPS);
        assertEquals(6999.999999 / 83 - 0.123456, budget.leftTodayMb(), EPS);
        assertEquals(6999.876543, budget.planLeftMb(), EPS);
        assertEquals(6999.876543 / 82, budget.tomorrowMb(), EPS);
        assertEquals("1 MB", Budget.mb(1));
        assertEquals("1.2 MB", Budget.mb(1.2));
        assertEquals("1.24 MB", Budget.mb(1.239));
    }

    @Test public void invalidInputsAndInactivePlansAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Plan(0, 84, START));
        assertThrows(IllegalArgumentException.class, () -> new Plan(-1, 84, START));
        assertThrows(IllegalArgumentException.class, () -> new Plan(6000, 0, START));
        assertThrows(IllegalArgumentException.class, () -> new Plan(6000, -1, START));
        Plan plan = new Plan(6000, 84, START);
        assertThrows(IllegalArgumentException.class, () -> new Budget(plan, SECOND_DAY, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Budget(plan, SECOND_DAY, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> new Budget(plan, ACTIVATION.minusMillis(1), 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Budget(plan, EXPIRY, 0, 0));
    }
}
