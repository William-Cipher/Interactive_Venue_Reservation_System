package com.civrs.modules.ext.announcement;

import jakarta.validation.constraints.*;

public final class AnnouncementDtos {
    private AnnouncementDtos() {}
    public record AnnouncementVO(String id, String title, String content, String publishedAt) {}
    public record AnnouncementAdminVO(String id, String title, String content, String status, String startAt, String endAt,
                                      Integer version, String createdAt, String updatedAt) {}
    public record AnnouncementUpsert(@NotBlank @Size(max = 150) String title, @NotBlank String content,
                                     @NotBlank String startAt, @NotBlank String endAt,
                                     @NotBlank @Pattern(regexp = "DRAFT|PUBLISHED|OFFLINE") String status, Integer version) {}
}
