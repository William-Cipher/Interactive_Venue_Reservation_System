package com.civrs.modules.ext.checkin;

import com.civrs.modules.ext.checkin.CheckinDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/v1/admin/checkins")
@PreAuthorize("hasAnyRole('VENUE_ADMIN','SYSTEM_ADMIN')")
public class AdminCheckinController {
    private final CheckinService service;
    public AdminCheckinController(CheckinService service) { this.service = service; }
    @GetMapping("/preview")
    public ApiResponse<CheckinDtos.CheckinPreviewVO> preview(@RequestParam long reservationId) { return ApiResponse.ok(service.preview(SecurityUtils.userId(), reservationId)); }
    @PostMapping("")
    public ApiResponse<CheckinDtos.CheckinResult> confirm(@Valid @RequestBody CheckinDtos.CheckinConfirmRequest req) { return ApiResponse.ok(service.confirm(SecurityUtils.userId(), req)); }
}

