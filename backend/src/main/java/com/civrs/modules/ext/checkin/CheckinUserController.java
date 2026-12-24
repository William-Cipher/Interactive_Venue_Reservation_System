package com.civrs.modules.ext.checkin;

import com.civrs.modules.ext.checkin.CheckinDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/v1/reservations")
public class CheckinUserController {
    private final CheckinService service;
    public CheckinUserController(CheckinService service) { this.service = service; }
    @PostMapping("/{id}/checkin")
    public ApiResponse<CheckinDtos.CheckinResult> selfCheckin(@PathVariable long id,
            @Valid @RequestBody CheckinDtos.SelfCheckinRequest req) {
        return ApiResponse.ok(service.selfCheckin(SecurityUtils.userId(), id, req.version()));
    }

    @GetMapping("/{id}/checkin-ticket")
    public ApiResponse<CheckinDtos.CheckinTicketVO> ticket(@PathVariable long id) { return ApiResponse.ok(service.ticket(SecurityUtils.userId(), id)); }
}
