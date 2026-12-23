package com.civrs.modules.ext.review;

import com.civrs.common.api.PageResult;
import com.civrs.modules.ext.review.ReviewDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.modules.ext.review.ReviewDtos.*;
import com.civrs.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/admin/reviews")
@PreAuthorize("hasAnyRole('VENUE_ADMIN','SYSTEM_ADMIN')")

public class AdminReviewController {
    private final ReviewService service;
    public AdminReviewController(ReviewService service) { this.service = service; }
    @GetMapping("")
    public ApiResponse<PageResult<ReviewAdminVO>> list(@RequestParam(required = false) Long venueId, @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "1") long page, @RequestParam(defaultValue = "10") long pageSize) {
        return ApiResponse.ok(service.adminList(SecurityUtils.userId(), venueId, status, page, pageSize));
    }
    @PatchMapping("/{id}/status")
    public ApiResponse<ReviewAdminVO> moderate(@PathVariable long id, @Valid @RequestBody ReviewDtos.ReviewStatusPatch req) {
        return ApiResponse.ok(service.moderate(SecurityUtils.userId(), id, req));
    }
}

