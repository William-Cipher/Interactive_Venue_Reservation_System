package com.civrs.modules.ext.stats;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.Map;


@RestController
@RequestMapping("/api/v1/admin/stats")
@PreAuthorize("hasAnyRole('VENUE_ADMIN','SYSTEM_ADMIN')")
public class StatsController {
    private final StatsService service;
    public StatsController(StatsService service) { this.service = service; }
    @GetMapping("/overview")
    public ApiResponse<Map<String, Object>> overview(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, @RequestParam(required = false) Long venueId) {
        return ApiResponse.ok(service.overview(SecurityUtils.userId(), from, to, venueId));
    }
}

