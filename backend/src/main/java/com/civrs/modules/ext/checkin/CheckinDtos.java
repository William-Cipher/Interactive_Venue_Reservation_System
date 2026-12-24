package com.civrs.modules.ext.checkin;

import com.civrs.modules.core.reservation.ReservationDtos;

import com.civrs.modules.core.reservation.ReservationDtos.Applicant;
import com.civrs.modules.core.reservation.ReservationDtos.ReservationDetail;
import com.civrs.modules.core.reservation.ReservationDtos.ReservationSummary;
import jakarta.validation.constraints.*;

public final class CheckinDtos {
    private CheckinDtos() {}
    public record CheckinTicketVO(String reservationId, String qrPayload, String windowStart, String windowEnd,
                                  String checkinStatus, String reason, String serverTime) {}
    public record CheckinPreviewVO(ReservationSummary reservation, Applicant applicant, Integer version,
                                   String windowStart, String windowEnd, boolean canConfirm, String reason) {}
    public record SelfCheckinRequest(@NotNull Integer version) {}
    public record CheckinConfirmRequest(@NotBlank String reservationId, @NotNull Integer version) {}
    public record CheckinResult(String checkinId, String checkedInAt, ReservationDetail reservation) {}
}
