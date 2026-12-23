package com.civrs.modules.ext.notification;

import com.civrs.common.api.PageResult;
import com.civrs.modules.ext.notification.NotificationDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService service;
    public NotificationController(NotificationService service) { this.service = service; }
    @GetMapping("/my")
    public ApiResponse<PageResult<NotificationDtos.NotificationVO>> my(@RequestParam(required = false) Boolean isRead,
        @RequestParam(required = false) String type, @RequestParam(defaultValue = "1") long page, @RequestParam(defaultValue = "10") long pageSize) {
        return ApiResponse.ok(service.myList(SecurityUtils.userId(), isRead, type, page, pageSize));
    }
    @GetMapping("/unread-count")
    public ApiResponse<NotificationDtos.UnreadCount> unread() { return ApiResponse.ok(service.unread(SecurityUtils.userId())); }
    @PostMapping("/{id}/read")
    public ApiResponse<NotificationDtos.NotificationVO> read(@PathVariable long id) { return ApiResponse.ok(service.markRead(SecurityUtils.userId(), id)); }
    @PostMapping("/read-all")
    public ApiResponse<NotificationDtos.ReadAllResult> readAll() { return ApiResponse.ok(service.readAll(SecurityUtils.userId())); }
}

