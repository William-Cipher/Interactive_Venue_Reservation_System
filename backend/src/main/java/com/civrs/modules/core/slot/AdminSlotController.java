package com.civrs.modules.core.slot;

import com.civrs.common.api.ApiResponse;
import com.civrs.modules.core.venue.VenueDtos;
import com.civrs.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;


@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyRole('VENUE_ADMIN','SYSTEM_ADMIN')")
public class AdminSlotController {
    private final TimeSlotService service;
    public AdminSlotController(TimeSlotService service) { this.service = service; }

    @GetMapping("/venues/{id}/slots")
    public ApiResponse<List<VenueDtos.SlotAdminVO>> list(@PathVariable long id,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ApiResponse.ok(service.listAdmin(SecurityUtils.userId(), id, startDate, endDate));
    }
    @PostMapping("/slots/batch")
    public ApiResponse<VenueDtos.SlotBatchResult> batch(@Valid @RequestBody VenueDtos.SlotBatchRequest req) {
        return ApiResponse.ok(service.batchCreate(SecurityUtils.userId(), req));
    }
    @DeleteMapping("/slots/{id}")
    public ApiResponse<Boolean> delete(@PathVariable long id, @RequestParam int version) {
        service.delete(SecurityUtils.userId(), id, version);
        return ApiResponse.ok(true);
    }
    @PutMapping("/slots/{id}")
    public ApiResponse<VenueDtos.SlotAdminVO> update(@PathVariable long id, @Valid @RequestBody VenueDtos.SlotUpdate req) {
        return ApiResponse.ok(service.update(SecurityUtils.userId(), id, req));
    }
    @PatchMapping("/slots/{id}/status")
    public ApiResponse<VenueDtos.SlotAdminVO> status(@PathVariable long id, @Valid @RequestBody VenueDtos.SlotStatusPatch req) {
        return ApiResponse.ok(service.changeStatus(SecurityUtils.userId(), id, req));
    }
}
