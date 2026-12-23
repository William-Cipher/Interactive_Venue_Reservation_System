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
    void cancelCutoffAndCheckinWindowIncludeExactBoundaries() {
        // 14:00 开始，提前 60 分钟取消，即 13:00:00 仍可取消
        assertDoesNotThrow(() -> BookingRules.assertUserCancellable("PENDING", DATE, LocalTime.of(14, 0), 60, DATE.atTime(13, 0)));
        assertThrows(BizException.class, () -> BookingRules.assertUserCancellable("APPROVED", DATE, LocalTime.of(14, 0), 60, DATE.atTime(13, 0, 1)));

        LocalDateTime openAt = DATE.atTime(13, 30);
        assertTrue(BookingRules.inCheckinWindow("APPROVED", DATE, LocalTime.of(14, 0), LocalTime.of(16, 0), openAt));
        assertTrue(BookingRules.inCheckinWindow("APPROVED", DATE, LocalTime.of(14, 0), LocalTime.of(16, 0), DATE.atTime(16, 0)));
        assertFalse(BookingRules.inCheckinWindow("PENDING", DATE, LocalTime.of(14, 0), LocalTime.of(16, 0), DATE.atTime(14, 0)));
    }
}
