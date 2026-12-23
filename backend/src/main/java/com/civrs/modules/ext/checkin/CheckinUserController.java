package com.civrs.modules.ext.checkin;

import com.civrs.modules.ext.checkin.CheckinDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/v1/reservations")
public class CheckinUserController {
    private final CheckinService service;
    public CheckinUserController(CheckinService service) { this.service = service; }
    @GetMapping("/{id}/checkin-ticket")
    public ApiResponse<CheckinDtos.CheckinTicketVO> ticket(@PathVariable long id) { return ApiResponse.ok(service.ticket(SecurityUtils.userId(), id)); }
}

