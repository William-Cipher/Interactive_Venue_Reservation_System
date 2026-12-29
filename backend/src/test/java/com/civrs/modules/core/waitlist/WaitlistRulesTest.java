package com.civrs.modules.core.waitlist;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WaitlistRulesTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 30);
    private static final LocalTime START = LocalTime.of(14, 0);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 29, 10, 0);

    @Test
    void onlyFullAndOpenFutureSlotsAcceptWaitlist() {
        assertTrue(WaitlistRules.isFullAndJoinable("OPEN", "OPEN", DATE, START, 0, NOW, 14));
        assertFalse(WaitlistRules.isFullAndJoinable("OPEN", "OPEN", DATE, START, 1, NOW, 14));
        assertFalse(WaitlistRules.isFullAndJoinable("MAINTENANCE", "OPEN", DATE, START, 0, NOW, 14));
        assertFalse(WaitlistRules.isFullAndJoinable("OPEN", "CLOSED", DATE, START, 0, NOW, 14));
        assertFalse(WaitlistRules.isFullAndJoinable("OPEN", "OPEN", DATE, START, 0, DATE.atTime(START), 14));
        assertFalse(WaitlistRules.isFullAndJoinable("OPEN", "OPEN", DATE.plusDays(15), START, 0, NOW, 14));
    }

    @Test
    void promotionNeedsWholeRequestToFitReleasedCapacity() {
        assertTrue(WaitlistRules.fits(3, 3));
        assertFalse(WaitlistRules.fits(2, 3));
        assertFalse(WaitlistRules.fits(5, 0));
        assertFalse(WaitlistRules.fits(5, null));
    }

    @Test
    void firstComeFirstServedButSkipGroupsThatCannotFitWithoutCancellingThem() {
        // 3 个空位：4 人组装不下，顺延给后面第一个装得下的 2 人组；4 人组仍保留资格。
        assertEquals(1, WaitlistRules.firstFittingIndex(List.of(4, 2, 1), 3));
        assertEquals(2, WaitlistRules.firstFittingIndex(List.of(4, 2, 1), 1));
        assertEquals(0, WaitlistRules.firstFittingIndex(List.of(1, 2, 3), 1));
        assertEquals(-1, WaitlistRules.firstFittingIndex(List.of(4, 3), 2));
        assertEquals(-1, WaitlistRules.firstFittingIndex(List.of(), 5));
    }

    @Test
    void waitingEntryExpiresWhenSlotStartsButPromotedEntryKeepsItsStatus() {
        assertEquals("WAITING", WaitlistRules.effectiveStatus("WAITING", DATE, START, NOW));
        assertEquals("EXPIRED", WaitlistRules.effectiveStatus("WAITING", DATE, START, DATE.atTime(START)));
        assertEquals("EXPIRED", WaitlistRules.effectiveStatus("WAITING", DATE, START, DATE.atTime(START).plusSeconds(1)));
        assertEquals("PROMOTED", WaitlistRules.effectiveStatus("PROMOTED", DATE, START, DATE.atTime(START).plusHours(1)));
        assertEquals("CANCELLED", WaitlistRules.effectiveStatus("CANCELLED", DATE, START, NOW));
    }
}
