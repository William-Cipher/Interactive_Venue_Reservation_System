package com.civrs.modules.core.waitlist;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class WaitlistController {
    private final WaitlistService service;

    public WaitlistController(WaitlistService service) { this.service = service; }

    @PostMapping("/waitlists")
    public ApiResponse<WaitlistDtos.WaitlistEntryVO> join(@Valid @RequestBody WaitlistDtos.WaitlistJoinRequest req) {
        return ApiResponse.ok(service.join(SecurityUtils.userId(), req));
    }

    @GetMapping("/waitlists/my")
    public ApiResponse<List<WaitlistDtos.WaitlistEntryVO>> my() {
        return ApiResponse.ok(service.myList(SecurityUtils.userId()));
    }

    @PostMapping("/waitlists/{id}/cancel")
    public ApiResponse<WaitlistDtos.WaitlistEntryVO> cancel(@PathVariable long id) {
        return ApiResponse.ok(service.cancel(SecurityUtils.userId(), id));
    }
}
