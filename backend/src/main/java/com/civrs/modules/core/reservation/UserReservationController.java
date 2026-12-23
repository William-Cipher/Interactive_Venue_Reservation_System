package com.civrs.modules.core.reservation;

import com.civrs.common.api.PageResult;
import com.civrs.modules.core.reservation.ReservationDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/reservations")

public class UserReservationController {
    private final ReservationService service;
    public UserReservationController(ReservationService service) { this.service = service; }
    @PostMapping("")
    public ApiResponse<ReservationDtos.ReservationDetail> create(@RequestHeader("Idempotency-Key") String idemKey, @Valid @RequestBody ReservationDtos.ReservationCreate req) {
        return ApiResponse.ok(service.create(SecurityUtils.userId(), idemKey, req));
    }
    @GetMapping("/my")
    public ApiResponse<PageResult<ReservationDtos.ReservationSummary>> my(@RequestParam(required = false) String status,
        @RequestParam(defaultValue = "1") long page, @RequestParam(defaultValue = "10") long pageSize) {
        return ApiResponse.ok(service.myList(SecurityUtils.userId(), status, page, pageSize));
    }
    @GetMapping("/{id}")
    public ApiResponse<ReservationDtos.ReservationDetail> detail(@PathVariable long id) {
        return ApiResponse.ok(service.userDetail(SecurityUtils.userId(), id));
    }
    @PostMapping("/{id}/cancel")
    public ApiResponse<ReservationDtos.ReservationDetail> cancel(@PathVariable long id, @Valid @RequestBody ReservationDtos.CancelRequest req) {
        return ApiResponse.ok(service.cancelByUser(SecurityUtils.userId(), id, req));
    }
}

