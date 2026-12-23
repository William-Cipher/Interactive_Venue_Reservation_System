package com.civrs.modules.ext.review;

import com.baomidou.mybatisplus.annotation.IdType;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
@TableName("review")
public class Review {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long venueId;

    private Long reservationId;

    private Long userId;

    private Integer rating;

    private String content;

    private Boolean anonymousFlag;

    private String status;

    private String hideReason;

    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public Review() {}
    public Review(Long id, Long venueId, Long reservationId, Long userId, Integer rating, String content, Boolean anonymousFlag, String status, String hideReason, Integer version, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.venueId = venueId;
        this.reservationId = reservationId;
        this.userId = userId;
        this.rating = rating;
        this.content = content;
        this.anonymousFlag = anonymousFlag;
        this.status = status;
        this.hideReason = hideReason;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getVenueId() { return venueId; }
    public void setVenueId(Long venueId) { this.venueId = venueId; }

    public Long getReservationId() { return reservationId; }
    public void setReservationId(Long reservationId) { this.reservationId = reservationId; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Integer getRating() { return rating; }
    public void setRating(Integer rating) { this.rating = rating; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public Boolean getAnonymousFlag() { return anonymousFlag; }
    public void setAnonymousFlag(Boolean anonymousFlag) { this.anonymousFlag = anonymousFlag; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getHideReason() { return hideReason; }
    public void setHideReason(String hideReason) { this.hideReason = hideReason; }

    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

}
