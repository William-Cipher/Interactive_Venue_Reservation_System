package com.civrs.modules.core.iam;

import com.civrs.common.api.PageResult;
import com.civrs.modules.core.iam.IamDtos;

import com.civrs.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('SYSTEM_ADMIN')")
public class UserAdminController {
    private final UserAdminService service;
    public UserAdminController(UserAdminService service) { this.service = service; }

    @GetMapping("")
    public ApiResponse<PageResult<IamDtos.UserAdminVO>> list(@RequestParam(defaultValue = "1") long page,
        @RequestParam(defaultValue = "10") long pageSize, @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String role, @RequestParam(required = false) String status) {
        return ApiResponse.ok(service.list(page, pageSize, keyword, role, status));
    }
    @PatchMapping("/{id}/status")
    public ApiResponse<IamDtos.UserAdminVO> status(@PathVariable long id, @Valid @RequestBody IamDtos.StatusPatch req) {
        return ApiResponse.ok(service.updateStatus(id, req));
    }
    @PutMapping("/{id}/roles")
    public ApiResponse<IamDtos.UserAdminVO> roles(@PathVariable long id, @Valid @RequestBody IamDtos.RolesPut req) {
        return ApiResponse.ok(service.updateRoles(id, req));
    }
}

