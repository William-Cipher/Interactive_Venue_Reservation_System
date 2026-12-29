package com.civrs.modules.core.waitlist;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class WaitlistDtos {
    private WaitlistDtos() {}

    public record WaitlistJoinRequest(
            @NotBlank String slotId,
            @NotBlank String bookingDate,
            @NotNull @Min(1) @Max(200) Integer peopleCount,
            @NotBlank @Size(max = 200) String purpose) {}

    public record WaitlistEntryVO(
            String id, String venueId, String venueName, String venueLocation, String slotId,
            String bookingDate, String startTime, String endTime, Integer peopleCount, String purpose,
            String status, Integer position, Integer waitingCount, String promotedReservationId,
            String statusReason, String createdAt, String updatedAt) {}
}
