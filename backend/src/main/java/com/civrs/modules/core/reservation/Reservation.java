package com.civrs.modules.core.reservation;

import com.baomidou.mybatisplus.annotation.IdType;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;
@TableName("reservation")
public class Reservation {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long venueId;

    private Long slotId;

    private LocalDate bookingDate;

    private LocalTime startTime;

    private LocalTime endTime;

    private String venueName;

    private String venueLocation;

    private Integer peopleCount;

    private Boolean exclusiveBooking;

    public Boolean getExclusiveBooking() { return exclusiveBooking; }
    public void setExclusiveBooking(Boolean exclusiveBooking) { this.exclusiveBooking = exclusiveBooking; }

    private String purpose;

    private String status;

    private String rejectReason;

    private String cancelReason;

    private Long operatorId;

    private LocalDateTime reviewedAt;

    private LocalDateTime cancelledAt;

    private LocalDateTime checkedInAt;

    private String idempotencyKey;

    private String requestHash;

    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public Reservation() {}
    public Reservation(Long id, Long userId, Long venueId, Long slotId, LocalDate bookingDate, LocalTime startTime, LocalTime endTime, String venueName, String venueLocation, Integer peopleCount, String purpose, String status, String rejectReason, String cancelReason, Long operatorId, LocalDateTime reviewedAt, LocalDateTime cancelledAt, LocalDateTime checkedInAt, String idempotencyKey, String requestHash, Integer version, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.userId = userId;
        this.venueId = venueId;
        this.slotId = slotId;
        this.bookingDate = bookingDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.venueName = venueName;
        this.venueLocation = venueLocation;
        this.peopleCount = peopleCount;
        this.purpose = purpose;
        this.status = status;
        this.rejectReason = rejectReason;
        this.cancelReason = cancelReason;
        this.operatorId = operatorId;
        this.reviewedAt = reviewedAt;
        this.cancelledAt = cancelledAt;
        this.checkedInAt = checkedInAt;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Long getVenueId() { return venueId; }
    public void setVenueId(Long venueId) { this.venueId = venueId; }

    public Long getSlotId() { return slotId; }
    public void setSlotId(Long slotId) { this.slotId = slotId; }

    public LocalDate getBookingDate() { return bookingDate; }
    public void setBookingDate(LocalDate bookingDate) { this.bookingDate = bookingDate; }

    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }

    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }

    public String getVenueName() { return venueName; }
    public void setVenueName(String venueName) { this.venueName = venueName; }

    public String getVenueLocation() { return venueLocation; }
    public void setVenueLocation(String venueLocation) { this.venueLocation = venueLocation; }

    public Integer getPeopleCount() { return peopleCount; }
    public void setPeopleCount(Integer peopleCount) { this.peopleCount = peopleCount; }

    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getRejectReason() { return rejectReason; }
    public void setRejectReason(String rejectReason) { this.rejectReason = rejectReason; }

    public String getCancelReason() { return cancelReason; }
    public void setCancelReason(String cancelReason) { this.cancelReason = cancelReason; }

    public Long getOperatorId() { return operatorId; }
    public void setOperatorId(Long operatorId) { this.operatorId = operatorId; }

    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }

    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(LocalDateTime cancelledAt) { this.cancelledAt = cancelledAt; }

    public LocalDateTime getCheckedInAt() { return checkedInAt; }
    public void setCheckedInAt(LocalDateTime checkedInAt) { this.checkedInAt = checkedInAt; }

    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }

    public String getRequestHash() { return requestHash; }
    public void setRequestHash(String requestHash) { this.requestHash = requestHash; }

    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

}
