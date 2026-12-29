package com.civrs.modules.ext.pairing;

import com.civrs.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class PairingRulesTest {
    @Test
    void validPairingParamsPassAndNormalizeDefaults() {
        assertDoesNotThrow(() -> PairingRules.validateParams(2, 2, "BEGINNER", "双打缺两位", 20));
        assertDoesNotThrow(() -> PairingRules.validateParams(1, 1, null, null, 4));
        assertEquals("ANY", PairingRules.normalizeSkill(null));
        assertEquals("ANY", PairingRules.normalizeSkill("  "));
        assertEquals("ADVANCED", PairingRules.normalizeSkill("ADVANCED"));
    }

    @Test
    void invalidNumbersOrCapacityExceedRejected() {
        assertEquals("VALIDATION_FAILED", assertThrows(BizException.class,
                () -> PairingRules.validateParams(0, 2, "ANY", null, 20)).getCode());
        assertEquals("VALIDATION_FAILED", assertThrows(BizException.class,
                () -> PairingRules.validateParams(null, 2, "ANY", null, 20)).getCode());
        // 2 + 3 = 5 > 场地容量 4
        BizException over = assertThrows(BizException.class,
                () -> PairingRules.validateParams(2, 3, "ANY", null, 4));
        assertEquals(409, over.getHttpStatus());
        assertEquals("PAIRING_NUMBERS_INVALID", over.getCode());
        assertEquals("PAIRING_NUMBERS_INVALID", assertThrows(BizException.class,
                () -> PairingRules.validateParams(2, 21, "ANY", null, 100)).getCode());
        assertEquals("VALIDATION_FAILED", assertThrows(BizException.class,
                () -> PairingRules.validateParams(1, 1, "PRO", null, 20)).getCode());
    }

    @Test
    void activeReservationRequiresPendingOrApprovedAndFutureStart() {
        LocalDate today = LocalDate.now();
        LocalTime future = LocalTime.of(23, 50);
        LocalDateTime now = LocalDateTime.of(today, LocalTime.of(12, 0));
        assertTrue(PairingRules.isActiveReservation("PENDING", today, LocalTime.of(18, 0), now));
        assertTrue(PairingRules.isActiveReservation("APPROVED", today, LocalTime.of(18, 0), now));
        assertFalse(PairingRules.isActiveReservation("CANCELLED", today, LocalTime.of(18, 0), now));
        assertFalse(PairingRules.isActiveReservation("COMPLETED", today, LocalTime.of(18, 0), now));
        assertFalse(PairingRules.isActiveReservation("APPROVED", today, LocalTime.of(11, 0), now));
    }

    @Test
    void effectiveStatusAndMaskingFollowRules() {
        assertEquals("OPEN", PairingRules.effectiveStatus("OPEN", 1));
        assertEquals("FULL", PairingRules.effectiveStatus("OPEN", 0));
        assertEquals("CLOSED", PairingRules.effectiveStatus("CLOSED", 5));
        assertEquals("CANCELLED", PairingRules.effectiveStatus("CANCELLED", 3));
        assertEquals("张*", PairingRules.displayOrganizerName("张三丰"));
        assertEquals("李", PairingRules.displayOrganizerName("李"));
        assertEquals("校园用户", PairingRules.displayOrganizerName(null));
    }
}
