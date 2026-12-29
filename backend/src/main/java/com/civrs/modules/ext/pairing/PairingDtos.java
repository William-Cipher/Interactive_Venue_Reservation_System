package com.civrs.modules.ext.pairing;

import com.civrs.modules.ext.api.PairingInput;
import jakarta.validation.constraints.*;

public final class PairingDtos {
    private PairingDtos() {}

    public record PairingCreateRequest(
        @NotBlank String reservationId,
        @NotNull @Min(1) Integer currentPeople,
        @NotNull @Min(1) Integer neededPeople,
        @Pattern(regexp = "ANY|BEGINNER|INTERMEDIATE|ADVANCED") String skillLevel,
        @Size(max = 200) String description
    ) {
        public PairingInput toInput() { return new PairingInput(currentPeople, neededPeople, skillLevel, description); }
    }

    public record PairingJoinRequest(@NotNull @Min(1) @Max(20) Integer peopleCount) {}

    public record PairingCardVO(
        String id, String reservationId, String venueId, String venueName, String slotId,
        String bookingDate, String startTime, String endTime,
        String organizerId, String organizerName,
        Integer currentPeople, Integer neededPeople, Integer joinedPeople, Integer remainingPeople,
        String skillLevel, String description, String status, String myStatus,
        Integer version, String createdAt
    ) {}
}
