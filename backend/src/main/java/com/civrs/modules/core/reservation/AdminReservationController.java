package com.civrs.modules.core.reservation;

import com.civrs.common.api.PageResult;
import com.civrs.modules.core.reservation.ReservationDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
@RestController
@RequestMapping("/api/v1/admin/reservations")
@PreAuthorize("hasAnyRole('VENUE_ADMIN','SYSTEM_ADMIN')")

public class AdminReservationController {
    private final ReservationService service;
    public AdminReservationController(ReservationService service) { this.service = service; }
    @GetMapping("")
    public ApiResponse<PageResult<ReservationDtos.ReservationAdminSummary>> list(
        @RequestParam(required = false) String status,
        @RequestParam(required = false) Long venueId,
        @RequestParam(required = false) Long userId,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate bookingDate,
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "1") long page,
        @RequestParam(defaultValue = "10") long pageSize) {
        return ApiResponse.ok(service.adminList(SecurityUtils.userId(), status, venueId, userId, bookingDate, keyword, page, pageSize));
    }
    @GetMapping("/{id}")
    public ApiResponse<ReservationDtos.ReservationAdminDetail> detail(@PathVariable long id) { return ApiResponse.ok(service.adminDetail(SecurityUtils.userId(), id)); }
    @PostMapping("/{id}/approve")
    public ApiResponse<ReservationDtos.ReservationAdminDetail> approve(@PathVariable long id, @Valid @RequestBody ReservationDtos.ApproveRequest req) { return ApiResponse.ok(service.approve(SecurityUtils.userId(), id, req)); }
    @PostMapping("/{id}/reject")
    public ApiResponse<ReservationDtos.ReservationAdminDetail> reject(@PathVariable long id, @Valid @RequestBody ReservationDtos.CancelReasonRequest req) { return ApiResponse.ok(service.reject(SecurityUtils.userId(), id, req)); }
    @PostMapping("/{id}/cancel")
    public ApiResponse<ReservationDtos.ReservationAdminDetail> cancel(@PathVariable long id, @Valid @RequestBody ReservationDtos.CancelReasonRequest req) { return ApiResponse.ok(service.forceCancel(SecurityUtils.userId(), id, req)); }
}
