package com.civrs.modules.ext.announcement;

import com.civrs.common.api.PageResult;
import com.civrs.modules.ext.announcement.AnnouncementDtos;

import com.civrs.common.api.ApiResponse;
import org.springframework.web.bind.annotation.*;


@io.swagger.v3.oas.annotations.security.SecurityRequirements
@RestController
@RequestMapping("/api/v1/announcements")
public class UserAnnouncementController {
    private final AnnouncementService service;
    public UserAnnouncementController(AnnouncementService service) { this.service = service; }
    @GetMapping("")
    public ApiResponse<PageResult<AnnouncementDtos.AnnouncementVO>> list(@RequestParam(defaultValue = "1") long page, @RequestParam(defaultValue = "10") long pageSize) {
        return ApiResponse.ok(service.publicList(page, pageSize));
    }
}
