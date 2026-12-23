package com.civrs.modules.ext.notification;

public final class NotificationDtos {
    private NotificationDtos() {}
    public record NotificationVO(String id, String type, String title, String content, String bizType, String bizId,
                                 Boolean isRead, String readAt, String createdAt) {}
    public record UnreadCount(long count) {}
    public record ReadAllResult(long updatedCount) {}
}
