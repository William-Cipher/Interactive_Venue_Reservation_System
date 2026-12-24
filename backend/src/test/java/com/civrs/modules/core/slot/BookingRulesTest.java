package com.civrs.modules.core.slot;

import com.civrs.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class BookingRulesTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 25);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 25, 9, 0);

    @Test
    void displayStatusCoversAvailableFullClosedAndBookingClosed() {
        assertEquals("AVAILABLE", BookingRules.slotDisplayStatus("OPEN", "OPEN", DATE, LocalTime.of(14, 0), 5, NOW, 14));
        assertEquals("FULL", BookingRules.slotDisplayStatus("OPEN", "OPEN", DATE, LocalTime.of(14, 0), 0, NOW, 14));
        assertEquals("CLOSED", BookingRules.slotDisplayStatus("MAINTENANCE", "OPEN", DATE, LocalTime.of(14, 0), 5, NOW, 14));
        assertEquals("BOOKING_CLOSED", BookingRules.slotDisplayStatus("OPEN", "OPEN", DATE, LocalTime.of(10, 0), 5, LocalDateTime.of(2026, 12, 25, 10, 0), 14));
        assertEquals("BOOKING_CLOSED", BookingRules.slotDisplayStatus("OPEN", "OPEN", DATE.plusDays(15), LocalTime.of(14, 0), 5, NOW, 14));
    }

    @Test
    void bookableRulesRejectFullAndOutOfWindowWithStableCodes() {
        BizException full = assertThrows(BizException.class, () ->
                BookingRules.assertBookable("OPEN", "OPEN", DATE, LocalTime.of(14, 0), 2, 3, 14, NOW));
        assertEquals("SLOT_FULL", full.getCode());
        assertEquals(409, full.getHttpStatus());

        BizException closed = assertThrows(BizException.class, () ->
                BookingRules.assertBookable("OPEN", "OPEN", DATE, LocalTime.of(14, 0), 10, 1, 14, DATE.atTime(14, 0)));
        assertEquals("BOOKING_WINDOW_CLOSED", closed.getCode());
    }

    @Test
    void pendingCanAlwaysCancelAndApprovedHonorsVenueCutoff() {
        LocalTime start = LocalTime.of(14, 0);
        assertDoesNotThrow(() -> BookingRules.assertUserCancellable("PENDING", DATE, start, 120, DATE.atTime(13, 59)));
        assertDoesNotThrow(() -> BookingRules.assertUserCancellable("APPROVED", DATE, start, 120, DATE.atTime(12, 0)));
        assertThrows(BizException.class, () -> BookingRules.assertUserCancellable("APPROVED", DATE, start, 120, DATE.atTime(12, 0, 1)));
        assertThrows(BizException.class, () -> BookingRules.assertUserCancellable("COMPLETED", DATE, start, 0, NOW));
    }

    @Test
    void checkinHasInclusiveBoundsAndCannotOutlastTheSlot() {
        LocalTime start = LocalTime.of(14, 0), end = LocalTime.of(16, 0);
        assertFalse(BookingRules.inCheckinWindow("APPROVED", DATE, start, end, DATE.atTime(13, 44, 59)));
        assertTrue(BookingRules.inCheckinWindow("APPROVED", DATE, start, end, DATE.atTime(13, 45)));
        assertTrue(BookingRules.inCheckinWindow("APPROVED", DATE, start, end, DATE.atTime(14, 30)));
        assertFalse(BookingRules.inCheckinWindow("APPROVED", DATE, start, end, DATE.atTime(14, 30, 1)));
        assertFalse(BookingRules.inCheckinWindow("APPROVED", DATE, start, LocalTime.of(14, 5), DATE.atTime(14, 6)));
        assertFalse(BookingRules.inCheckinWindow("PENDING", DATE, start, end, DATE.atTime(14, 0)));
    }

    @Test
    void exclusiveSlotOccupiesTheWholeWindowEvenForSmallGroups() {
        TimeSlot slot = new TimeSlot();
        slot.setCapacity(12);
        slot.setReservedCount(3);
        slot.setExclusiveBooking(true);
        assertEquals(0, slot.remaining());
        slot.setExclusiveBooking(false);
        assertEquals(9, slot.remaining());
        slot.setReservedCount(0);
        assertEquals(12, slot.remaining());
    }
}
