package com.civrs.modules.ext.pairing;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;
import java.time.LocalDateTime;

@TableName("pairing_post")
public class PairingPost {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long reservationId;

    private Long venueId;

    private Long slotId;

    private LocalDate bookingDate;

    private Long organizerId;

    private Integer currentPeople;

    private Integer neededPeople;

    private Integer joinedPeople;

    private String skillLevel;

    private String description;

    private String status;

    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public PairingPost() {}

    public Long getId() { return id; }
    public void setId(Long v) { this.id = v; }
    public Long getReservationId() { return reservationId; }
    public void setReservationId(Long v) { this.reservationId = v; }
    public Long getVenueId() { return venueId; }
    public void setVenueId(Long v) { this.venueId = v; }
    public Long getSlotId() { return slotId; }
    public void setSlotId(Long v) { this.slotId = v; }
    public LocalDate getBookingDate() { return bookingDate; }
    public void setBookingDate(LocalDate v) { this.bookingDate = v; }
    public Long getOrganizerId() { return organizerId; }
    public void setOrganizerId(Long v) { this.organizerId = v; }
    public Integer getCurrentPeople() { return currentPeople; }
    public void setCurrentPeople(Integer v) { this.currentPeople = v; }
    public Integer getNeededPeople() { return neededPeople; }
    public void setNeededPeople(Integer v) { this.neededPeople = v; }
    public Integer getJoinedPeople() { return joinedPeople; }
    public void setJoinedPeople(Integer v) { this.joinedPeople = v; }
    public String getSkillLevel() { return skillLevel; }
    public void setSkillLevel(String v) { this.skillLevel = v; }
    public String getDescription() { return description; }
    public void setDescription(String v) { this.description = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { this.status = v; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer v) { this.version = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime v) { this.createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime v) { this.updatedAt = v; }
}
