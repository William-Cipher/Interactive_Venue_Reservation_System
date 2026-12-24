package com.civrs.modules.core.venue;

import com.civrs.common.api.PageResult;
import com.civrs.modules.core.venue.VenueDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/v1/admin/venues")
@PreAuthorize("hasAnyRole('VENUE_ADMIN','SYSTEM_ADMIN')")
public class AdminVenueController {
    private final VenueService service;
    public AdminVenueController(VenueService service) { this.service = service; }

    @GetMapping("")
    public ApiResponse<PageResult<VenueDtos.VenueAdminVO>> list(@RequestParam(defaultValue = "1") long page,
        @RequestParam(defaultValue = "10") long pageSize, @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String type, @RequestParam(required = false) String status) {
        return ApiResponse.ok(service.listAdmin(SecurityUtils.userId(), page, pageSize, keyword, type, status));
    }
    @PostMapping("")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    public ApiResponse<VenueDtos.VenueDetail> create(@Valid @RequestBody VenueDtos.VenueUpsert req) {
        return ApiResponse.ok(service.adminCreate(SecurityUtils.userId(), req));
    }
    @GetMapping("/{id}")
    public ApiResponse<VenueDtos.VenueAdminVO> detail(@PathVariable long id) {
        return ApiResponse.ok(service.adminDetail(SecurityUtils.userId(), id));
    }
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    public ApiResponse<Boolean> delete(@PathVariable long id, @RequestParam int version) {
        service.delete(SecurityUtils.userId(), id, version);
        return ApiResponse.ok(true);
    }
    @PutMapping("/{id}")
    public ApiResponse<VenueDtos.VenueAdminVO> update(@PathVariable long id, @Valid @RequestBody VenueDtos.VenueUpsert req) {
        return ApiResponse.ok(service.adminUpdate(SecurityUtils.userId(), id, req));
    }
    @PutMapping("/{id}/managers")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    public ApiResponse<VenueDtos.ManagersView> managers(@PathVariable long id, @Valid @RequestBody VenueDtos.ManagersPut req) {
        return ApiResponse.ok(service.updateManagers(id, req));
    }
    @PatchMapping("/{id}/status")
    public ApiResponse<VenueDtos.VenueAdminVO> status(@PathVariable long id, @Valid @RequestBody VenueDtos.StatusVenuePatch req) {
        return ApiResponse.ok(service.changeStatus(SecurityUtils.userId(), id, req));
    }
}
