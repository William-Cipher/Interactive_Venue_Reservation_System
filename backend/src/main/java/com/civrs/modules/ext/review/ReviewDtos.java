package com.civrs.modules.ext.review;

import jakarta.validation.constraints.*;

public final class ReviewDtos {
    private ReviewDtos() {}
    public record ReviewCreate(@NotBlank String reservationId, @NotNull @Min(1) @Max(5) Integer rating,
                               @Size(max = 500) String content, Boolean anonymous) {}
    public record PublicReviewVO(String id, Integer rating, String content, String authorName, String createdAt) {}
    public record MyReviewVO(String id, String venueId, String reservationId, Integer rating, String content,
                             String authorName, String status, Integer version, String createdAt) {}
    public record ReviewAdminVO(String id, String venueId, String reservationId, Integer rating, String content,
                                String authorName, String userAccount, String status, String hideReason, Integer version, String createdAt) {}
    public record ReviewStatusPatch(@NotBlank @Pattern(regexp = "PUBLISHED|HIDDEN") String status,
                                    @NotNull Integer version, @Size(max = 200) String reason) {}
}
