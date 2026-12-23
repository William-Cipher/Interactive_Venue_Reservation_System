package com.civrs.modules.ext.notification;

import com.baomidou.mybatisplus.annotation.IdType;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
@TableName("notification")
public class Notification {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String eventId;

    private String notificationType;

    private Long recipientId;

    private String title;

    private String content;

    private String bizType;

    private String bizId;

    private Boolean isRead;

    private LocalDateTime readAt;

    private LocalDateTime createdAt;

    public Notification() {}
    public Notification(Long id, String eventId, String notificationType, Long recipientId, String title, String content, String bizType, String bizId, Boolean isRead, LocalDateTime readAt, LocalDateTime createdAt) {
        this.id = id;
        this.eventId = eventId;
        this.notificationType = notificationType;
        this.recipientId = recipientId;
        this.title = title;
        this.content = content;
        this.bizType = bizType;
        this.bizId = bizId;
        this.isRead = isRead;
        this.readAt = readAt;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }

    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }

    public Long getRecipientId() { return recipientId; }
    public void setRecipientId(Long recipientId) { this.recipientId = recipientId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getBizType() { return bizType; }
    public void setBizType(String bizType) { this.bizType = bizType; }

    public String getBizId() { return bizId; }
    public void setBizId(String bizId) { this.bizId = bizId; }

    public Boolean getIsRead() { return isRead; }
    public void setIsRead(Boolean isRead) { this.isRead = isRead; }

    public LocalDateTime getReadAt() { return readAt; }
    public void setReadAt(LocalDateTime readAt) { this.readAt = readAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

}
