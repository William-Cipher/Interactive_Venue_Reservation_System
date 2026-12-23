package com.civrs.modules.core.venue;

import com.baomidou.mybatisplus.annotation.IdType;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalTime;
import java.time.LocalDateTime;
@TableName("venue")
public class Venue {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private String type;

    private String location;

    private Integer capacity;

    private String description;

    private String coverUrl;

    private String imageUrls;

    private LocalTime openTime;

    private LocalTime closeTime;

    private String status;

    private Integer maxAdvanceDays;

    private Integer cancelBeforeMinutes;

    private Integer maxPeoplePerBooking;

    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public Venue() {}
    public Venue(Long id, String name, String type, String location, Integer capacity, String description, String coverUrl, String imageUrls, LocalTime openTime, LocalTime closeTime, String status, Integer maxAdvanceDays, Integer cancelBeforeMinutes, Integer maxPeoplePerBooking, Integer version, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.location = location;
        this.capacity = capacity;
        this.description = description;
        this.coverUrl = coverUrl;
        this.imageUrls = imageUrls;
        this.openTime = openTime;
        this.closeTime = closeTime;
        this.status = status;
        this.maxAdvanceDays = maxAdvanceDays;
        this.cancelBeforeMinutes = cancelBeforeMinutes;
        this.maxPeoplePerBooking = maxPeoplePerBooking;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public Integer getCapacity() { return capacity; }
    public void setCapacity(Integer capacity) { this.capacity = capacity; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCoverUrl() { return coverUrl; }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }

    public String getImageUrls() { return imageUrls; }
    public void setImageUrls(String imageUrls) { this.imageUrls = imageUrls; }

    public LocalTime getOpenTime() { return openTime; }
    public void setOpenTime(LocalTime openTime) { this.openTime = openTime; }

    public LocalTime getCloseTime() { return closeTime; }
    public void setCloseTime(LocalTime closeTime) { this.closeTime = closeTime; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Integer getMaxAdvanceDays() { return maxAdvanceDays; }
    public void setMaxAdvanceDays(Integer maxAdvanceDays) { this.maxAdvanceDays = maxAdvanceDays; }

    public Integer getCancelBeforeMinutes() { return cancelBeforeMinutes; }
    public void setCancelBeforeMinutes(Integer cancelBeforeMinutes) { this.cancelBeforeMinutes = cancelBeforeMinutes; }

    public Integer getMaxPeoplePerBooking() { return maxPeoplePerBooking; }
    public void setMaxPeoplePerBooking(Integer maxPeoplePerBooking) { this.maxPeoplePerBooking = maxPeoplePerBooking; }

    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

}
