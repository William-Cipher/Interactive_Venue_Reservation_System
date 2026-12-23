package com.civrs.modules.ext.review;

import com.civrs.common.api.PageResult;
import com.civrs.modules.ext.review.ReviewDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.modules.ext.review.ReviewDtos.*;
import com.civrs.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1")

public class ReviewController {
    private final ReviewService service;
    public ReviewController(ReviewService service) { this.service = service; }
    @PostMapping("/reviews")
    public ApiResponse<MyReviewVO> create(@Valid @RequestBody ReviewDtos.ReviewCreate req) { return ApiResponse.ok(service.create(SecurityUtils.userId(), req)); }
    @GetMapping("/venues/{id}/reviews")
    public ApiResponse<PageResult<PublicReviewVO>> publicList(@PathVariable long id, @RequestParam(defaultValue = "1") long page, @RequestParam(defaultValue = "10") long pageSize) {
        return ApiResponse.ok(service.publicList(id, page, pageSize));
    }
    @GetMapping("/reviews/my")
    public ApiResponse<PageResult<MyReviewVO>> my(@RequestParam(defaultValue = "1") long page, @RequestParam(defaultValue = "10") long pageSize) {
        return ApiResponse.ok(service.myList(SecurityUtils.userId(), page, pageSize));
    }
}

