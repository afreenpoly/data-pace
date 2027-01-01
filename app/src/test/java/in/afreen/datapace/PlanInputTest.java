package in.afreen.datapace;

import static org.junit.Assert.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.Test;

public class PlanInputTest {
    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 1, 12, 30);
    private static final Instant NOW = Instant.parse("2027-01-11T10:00:00Z");
    private static final Plan SAVED = new Plan(7000, 84, START).withBalance(5600, NOW, 654321);

    @Test public void selectedEndDateIncludesBothDatesAndSurvivesSaving() {
        LocalDate start = START.toLocalDate();
        assertEquals(1, PlanInput.validityDays(start, start));
        assertEquals(3, PlanInput.validityDays(LocalDate.of(2028, 2, 28), LocalDate.of(2028, 3, 1)));
        LocalDate end = LocalDate.of(2027, 3, 25);
        String days = String.valueOf(PlanInput.validityDays(start, end));
        assertEquals("84", days);
        assertEquals(end, PlanInput.endDate(start, days));
        for (boolean daily : new boolean[]{false, true}) {
            Plan plan = PlanInput.parse("7", days, START, daily, "", NOW, null, false);
            assertEquals(end, Plan.decode(plan.encode()).endDate());
        }
    }

    @Test public void endDateRespectsValidityLimits() {
        LocalDate start = START.toLocalDate();
        for (String days : new String[]{"", "0", "3651", "10000"})
            assertNull(PlanInput.endDate(start, days));
        assertEquals(3650, PlanInput.validityDays(start, PlanInput.endDate(start, "3650")));
        assertThrows(IllegalArgumentException.class, () -> PlanInput.validityDays(start, start.minusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> PlanInput.validityDays(start, start.plusDays(3650)));
    }

    @Test public void currentBalanceKeepsRechargeAndExpiry() {
        Plan plan = PlanInput.parse("7", "84", START, false, "5.6", NOW, null, false);
        assertEquals(7000, plan.totalMb);
        assertEquals(5600, plan.balanceMb);
        assertEquals(START, plan.start);
        assertEquals(74, plan.daysLeft(NOW));
        assertEquals("75.68 MB", Budget.mb(new Budget(plan, NOW, 0, 0).dailyMb()));
    }

    @Test public void oldMbPlansRoundTripThroughGbEditorWithoutRounding() {
        for (long mb : new long[]{1, 125, 1000, 1500, 6001, 7654, 1_000_000}) {
            Plan old = Plan.decode(mb + "|84|" + START);
            Plan plan = PlanInput.parse(PlanInput.gb(old.totalMb), "84", START, false, "", NOW, old, true);
            assertEquals(mb, plan.totalMb);
            assertNull(plan.balanceAt);
        }
    }

    @Test public void customDailyQuotasAcceptFractionalGbAndZeroBalance() {
        Plan plan = PlanInput.parse("1.5", "28", START, true, "0", NOW, null, false);
        assertTrue(plan.daily);
        assertEquals(1500, plan.totalMb);
        assertTrue(new Budget(plan, NOW, 0, 0).empty());
        assertEquals(1500, new Budget(plan, NOW, 0, 0).tomorrowMb(), 0);
        assertEquals(750, PlanInput.parse("2", "28", START, true, ".75", NOW, null, false).balanceMb);
    }

    @Test public void keepingBalanceDoesNotMoveTheMeasurementForward() {
        Instant later = NOW.plusSeconds(7200);
        Plan kept = PlanInput.parse("7", "84", START, false, "", later, SAVED, true);
        assertEquals(SAVED.encode(), kept.encode());
        Plan changed = PlanInput.parse("7", "84", START, false, "5.55", later, SAVED, true);
        assertEquals(later, changed.balanceAt);
        assertEquals(5550, changed.balanceMb);
        assertEquals(-1, changed.counterBytes);
        assertNull(PlanInput.parse("7", "84", START, false, "", later, SAVED, false).balanceAt);
    }

    @Test public void changingRechargeOrTypeDropsOldBalance() {
        assertNull(PlanInput.parse("7", "84", START.plusDays(1), false, "", NOW, SAVED, true).balanceAt);
        assertNull(PlanInput.parse("1", "28", START, true, "", NOW, SAVED, true).balanceAt);
        Plan daily = new Plan(1000, 28, START, true).withBalance(500, NOW);
        assertFalse(PlanInput.canKeep(daily, START, true, NOW.plusSeconds(86400)));
    }

    @Test public void invalidAmountsDatesAndIncompatibleEditsAreRejected() {
        for (String quota : new String[]{"", "-1", ".", "0", "1.0001", "1000.001", "1e2"})
            assertThrows(IllegalArgumentException.class, () ->
                    PlanInput.parse(quota, "84", START, false, "", NOW, null, false));
        for (String left : new String[]{"5.6011", "7.001", "-0.1"})
            assertThrows(IllegalArgumentException.class, () ->
                    PlanInput.parse("7", "84", START, false, left, NOW, SAVED, true));
        assertThrows(IllegalArgumentException.class, () ->
                PlanInput.parse("7", "84", START.plusMonths(1), false, "1", NOW, null, true));
        assertThrows(IllegalArgumentException.class, () ->
                PlanInput.parse("7", "1", START, false, "1", NOW, null, false));
        assertThrows(IllegalArgumentException.class, () ->
                PlanInput.parse("5", "84", START, false, "", NOW, SAVED, true));
    }
}
