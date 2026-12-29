package com.civrs.modules.core.reservation;

import com.civrs.modules.core.api.ReservationSnapshot;
import com.civrs.modules.ext.api.PairingInput;
import com.civrs.common.util.TimeUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class ReservationDtos {
    private ReservationDtos() {}
    public record ReservationCreate(@NotBlank String venueId, @NotBlank String slotId, @NotNull LocalDate bookingDate,
                                    @NotBlank @Size(max = 200) String purpose, @NotNull @Min(1) Integer peopleCount,
                                    @Valid PairingInput pairing) {}
    public record Applicant(String id, String name, String campusId, String account) {}
    public record ApprovalLogView(String fromStatus, String toStatus, String operatorId, String operatorName, String comment, String createdAt) {}
    public record ApproveRequest(@NotNull Integer version, @Size(max = 500) String comment) {}
    public record CancelRequest(@NotNull Integer version, @Size(max = 200) String reason) {}
    public record CancelReasonRequest(@NotNull Integer version, @NotBlank @Size(max = 200) String reason) {}

    public static class ReservationSummary {
        private String id, venueId, venueName, venueLocation, slotId, bookingDate, startTime, endTime, status, createdAt;
        private Integer peopleCount, version;
        public ReservationSummary() {}
        public String getId() { return id; } public void setId(String v) { id = v; }
        public String getVenueId() { return venueId; } public void setVenueId(String v) { venueId = v; }
        public String getVenueName() { return venueName; } public void setVenueName(String v) { venueName = v; }
        public String getVenueLocation() { return venueLocation; } public void setVenueLocation(String v) { venueLocation = v; }
        public String getSlotId() { return slotId; } public void setSlotId(String v) { slotId = v; }
        public String getBookingDate() { return bookingDate; } public void setBookingDate(String v) { bookingDate = v; }
        public String getStartTime() { return startTime; } public void setStartTime(String v) { startTime = v; }
        public String getEndTime() { return endTime; } public void setEndTime(String v) { endTime = v; }
        public Integer getPeopleCount() { return peopleCount; } public void setPeopleCount(Integer v) { peopleCount = v; }
        public String getStatus() { return status; } public void setStatus(String v) { status = v; }
        public String getCreatedAt() { return createdAt; } public void setCreatedAt(String v) { createdAt = v; }
        public Integer getVersion() { return version; } public void setVersion(Integer v) { version = v; }
        public static ReservationSummary from(Reservation r) { ReservationSummary s = new ReservationSummary(); fill(s, r); return s; }
        public static void fill(ReservationSummary s, Reservation r) {
            s.setId(String.valueOf(r.getId())); s.setVenueId(String.valueOf(r.getVenueId())); s.setVenueName(r.getVenueName());
            s.setVenueLocation(r.getVenueLocation()); s.setSlotId(String.valueOf(r.getSlotId())); s.setBookingDate(TimeUtil.date(r.getBookingDate()));
            s.setStartTime(TimeUtil.time(r.getStartTime())); s.setEndTime(TimeUtil.time(r.getEndTime())); s.setPeopleCount(r.getPeopleCount());
            s.setStatus(r.getStatus()); s.setCreatedAt(TimeUtil.iso(r.getCreatedAt())); s.setVersion(r.getVersion());
        }
        public static ReservationSummary fromSnapshot(ReservationSnapshot r) {
            ReservationSummary s = new ReservationSummary();
            s.setId(String.valueOf(r.id())); s.setVenueId(String.valueOf(r.venueId())); s.setVenueName(r.venueName()); s.setVenueLocation(r.venueLocation());
            s.setSlotId(String.valueOf(r.slotId())); s.setBookingDate(TimeUtil.date(r.bookingDate())); s.setStartTime(TimeUtil.time(r.startTime()));
            s.setEndTime(TimeUtil.time(r.endTime())); s.setPeopleCount(r.peopleCount()); s.setStatus(r.status()); s.setVersion(r.version()); s.setCreatedAt(TimeUtil.iso(r.createdAt()));
            return s;
        }
    }

    public static class ReservationDetail extends ReservationSummary {
        private String purpose, rejectReason, cancelReason, reviewedAt, cancelledAt, checkedInAt;
        private List<String> allowedActions = new ArrayList<>();
        public ReservationDetail() {}
        public String getPurpose() { return purpose; } public void setPurpose(String v) { purpose = v; }
        public String getRejectReason() { return rejectReason; } public void setRejectReason(String v) { rejectReason = v; }
        public String getCancelReason() { return cancelReason; } public void setCancelReason(String v) { cancelReason = v; }
        public String getReviewedAt() { return reviewedAt; } public void setReviewedAt(String v) { reviewedAt = v; }
        public String getCancelledAt() { return cancelledAt; } public void setCancelledAt(String v) { cancelledAt = v; }
        public String getCheckedInAt() { return checkedInAt; } public void setCheckedInAt(String v) { checkedInAt = v; }
        public List<String> getAllowedActions() { return allowedActions; } public void setAllowedActions(List<String> v) { allowedActions = v; }
        public static ReservationDetail of(Reservation r, List<String> actions) {
            ReservationDetail d = new ReservationDetail(); ReservationSummary.fill(d, r);
            d.setPurpose(r.getPurpose()); d.setRejectReason(r.getRejectReason()); d.setCancelReason(r.getCancelReason());
            d.setReviewedAt(TimeUtil.iso(r.getReviewedAt())); d.setCancelledAt(TimeUtil.iso(r.getCancelledAt())); d.setCheckedInAt(TimeUtil.iso(r.getCheckedInAt()));
            d.setAllowedActions(actions); return d;
        }
        public static ReservationDetail fromSnapshot(ReservationSnapshot r, String checkedInAt, List<String> actions) {
            ReservationDetail d = new ReservationDetail();
            d.setId(String.valueOf(r.id())); d.setVenueId(String.valueOf(r.venueId())); d.setVenueName(r.venueName()); d.setVenueLocation(r.venueLocation());
            d.setSlotId(String.valueOf(r.slotId())); d.setBookingDate(TimeUtil.date(r.bookingDate())); d.setStartTime(TimeUtil.time(r.startTime()));
            d.setEndTime(TimeUtil.time(r.endTime())); d.setPeopleCount(r.peopleCount()); d.setStatus(r.status()); d.setVersion(r.version());
            d.setCreatedAt(TimeUtil.iso(r.createdAt())); d.setReviewedAt(TimeUtil.iso(r.reviewedAt()));
            d.setPurpose(r.purpose()); d.setCheckedInAt(checkedInAt); d.setAllowedActions(actions); return d;
        }
    }

    public static class ReservationAdminSummary extends ReservationSummary {
        private Applicant applicant;
        public Applicant getApplicant() { return applicant; } public void setApplicant(Applicant v) { applicant = v; }
        public static ReservationAdminSummary of(Reservation r, Applicant a) {
            ReservationAdminSummary s = new ReservationAdminSummary(); ReservationSummary.fill(s, r); s.setApplicant(a); return s;
        }
    }

    public static class ReservationAdminDetail extends ReservationDetail {
        private Applicant applicant;
        private List<ApprovalLogView> approvalLogs = new ArrayList<>();
        public Applicant getApplicant() { return applicant; } public void setApplicant(Applicant v) { applicant = v; }
        public List<ApprovalLogView> getApprovalLogs() { return approvalLogs; } public void setApprovalLogs(List<ApprovalLogView> v) { approvalLogs = v; }
        public static ReservationAdminDetail of(Reservation r, List<String> actions, Applicant a, List<ApprovalLogView> logs) {
            ReservationAdminDetail d = new ReservationAdminDetail();
            ReservationDetail base = ReservationDetail.of(r, actions);
            ReservationSummary.fill(d, r);
            d.setPurpose(base.getPurpose()); d.setRejectReason(base.getRejectReason()); d.setCancelReason(base.getCancelReason());
            d.setReviewedAt(base.getReviewedAt()); d.setCancelledAt(base.getCancelledAt()); d.setCheckedInAt(base.getCheckedInAt()); d.setAllowedActions(actions);
            d.setApplicant(a); d.setApprovalLogs(logs); return d;
        }
    }
}
