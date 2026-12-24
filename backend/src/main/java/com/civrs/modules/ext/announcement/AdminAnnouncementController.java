package com.civrs.modules.ext.announcement;

import com.civrs.common.api.PageResult;
import com.civrs.modules.ext.announcement.AnnouncementDtos;

import com.civrs.common.api.ApiResponse;
import jakarta.validation.Valid;
import com.civrs.security.SecurityUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/v1/admin/announcements")
@PreAuthorize("hasRole('SYSTEM_ADMIN')")
public class AdminAnnouncementController {
    private final AnnouncementService service;
    public AdminAnnouncementController(AnnouncementService service) { this.service = service; }
    @GetMapping("")
    public ApiResponse<PageResult<AnnouncementDtos.AnnouncementAdminVO>> list(@RequestParam(required = false) String status,
        @RequestParam(defaultValue = "1") long page, @RequestParam(defaultValue = "10") long pageSize) { return ApiResponse.ok(service.adminList(status, page, pageSize)); }
    @PostMapping("")
    public ApiResponse<AnnouncementDtos.AnnouncementAdminVO> create(@Valid @RequestBody AnnouncementDtos.AnnouncementUpsert req) { return ApiResponse.ok(service.create(SecurityUtils.userId(), req)); }
    @PutMapping("/{id}")
    public ApiResponse<AnnouncementDtos.AnnouncementAdminVO> update(@PathVariable long id, @Valid @RequestBody AnnouncementDtos.AnnouncementUpsert req) { return ApiResponse.ok(service.update(SecurityUtils.userId(), id, req)); }
}
