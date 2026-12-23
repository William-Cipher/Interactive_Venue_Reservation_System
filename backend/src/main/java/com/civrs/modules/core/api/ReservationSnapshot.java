package com.civrs.modules.core.api;

import java.time.LocalDate;
import java.time.LocalTime;


public record ReservationSnapshot(
    Long id, Long userId, Long venueId, String venueName, String venueLocation, Long slotId,
    LocalDate bookingDate, LocalTime startTime, LocalTime endTime, Integer peopleCount,
    String status, Integer version, String purpose,
    String applicantName, String applicantCampusId, String applicantAccount
) {}

