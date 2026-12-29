package com.civrs.modules.core.venue;

import com.civrs.modules.ext.api.RatingSummary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public final class VenueDtos {
    private VenueDtos() {}
    public static final String TIME_RE = "^([01]\\d|2[0-3]):[0-5]\\d:[0-5]\\d$";
    public record VenueRules(@NotNull @Min(1) Integer maxAdvanceDays, @NotNull @Min(0) Integer cancelBeforeMinutes, @NotNull @Min(1) Integer maxPeoplePerBooking) {}
    public record VenueSummary(String id, String name, String type, String location, Integer capacity, String coverUrl, String status, RatingSummary ratingSummary) {}
    public record VenueDetail(String id, String name, String type, String location, Integer capacity, String coverUrl, String status,
                              RatingSummary ratingSummary, String description, List<String> imageUrls, String openTime, String closeTime,
                              Integer version, VenueRules rules) {}
    public record VenueAdminVO(String id, String name, String type, String location, Integer capacity, String coverUrl, String status,
                               RatingSummary ratingSummary, String description, List<String> imageUrls, String openTime, String closeTime,
                               Integer version, VenueRules rules, List<String> managerIds) {}
    public record VenueUpsert(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 50) String type,
        @NotBlank @Size(max = 150) String location,
        @NotNull @Min(1) Integer capacity,
        @Size(max = 2000) String description,
        @Size(max = 255) String coverUrl,
        List<String> imageUrls,
        @NotBlank @Pattern(regexp = TIME_RE) String openTime,
        @NotBlank @Pattern(regexp = TIME_RE) String closeTime,
        @NotNull @Valid VenueRules rules,
        Integer version
    ) {}
    public record StatusVenuePatch(@NotBlank @Pattern(regexp = "OPEN|MAINTENANCE|CLOSED") String status, @NotNull Integer version) {}
    public record ManagersPut(@NotNull List<String> managerIds, @NotNull Integer version) {}
    public record ManagersView(String venueId, List<String> managerIds, Integer version) {}

    public record SlotAvailability(String slotId, String startTime, String endTime, Integer capacity, Integer remaining, Integer maxBookablePeople, String status, boolean exclusive, Integer openPairingCount,
                                   Integer waitingCount, String myWaitlistId, Integer myWaitlistPosition) {
        public SlotAvailability(String slotId, String startTime, String endTime, Integer capacity, Integer remaining, Integer maxBookablePeople, String status, boolean exclusive, Integer openPairingCount) {
            this(slotId, startTime, endTime, capacity, remaining, maxBookablePeople, status, exclusive, openPairingCount, 0, null, null);
        }
        public SlotAvailability(String slotId, String startTime, String endTime, Integer capacity, Integer remaining, Integer maxBookablePeople, String status, boolean exclusive) {
            this(slotId, startTime, endTime, capacity, remaining, maxBookablePeople, status, exclusive, 0, 0, null, null);
        }
    }
    public record SlotDayView(String date, String serverTime, List<SlotAvailability> items) {}
    public record SlotAdminVO(String id, String venueId, String bookingDate, String startTime, String endTime, Integer capacity,
                              Integer reservedCount, Integer remaining, String status, Integer version, boolean exclusive) {}
    public record WindowItem(@NotBlank @Pattern(regexp = TIME_RE) String startTime, @NotBlank @Pattern(regexp = TIME_RE) String endTime,
                             @NotNull @Min(1) Integer capacity, Boolean exclusive) {}
    public record SlotBatchRequest(@NotBlank String venueId, @NotNull java.time.LocalDate startDate, @NotNull java.time.LocalDate endDate,
                                   @NotEmpty List<@NotNull @Min(1) @Max(7) Integer> daysOfWeek, @NotEmpty List<@NotNull @Valid WindowItem> windows) {}
    public record SlotBatchResult(Integer createdCount, Integer skippedCount) {}
    public record SlotUpdate(@NotBlank @Pattern(regexp = TIME_RE) String startTime, @NotBlank @Pattern(regexp = TIME_RE) String endTime, @NotNull @Min(1) Integer capacity, @NotNull Integer version) {}
    public record SlotStatusPatch(@NotBlank @Pattern(regexp = "OPEN|CLOSED") String status, @NotNull Integer version) {}
}
