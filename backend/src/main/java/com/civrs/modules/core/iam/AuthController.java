package com.civrs.modules.core.iam;

import com.civrs.modules.core.iam.IamDtos;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    public AuthController(AuthService authService) { this.authService = authService; }

    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @PostMapping("/register")
    public ApiResponse<IamDtos.AuthToken> register(@Valid @RequestBody IamDtos.RegisterRequest req) {
        return ApiResponse.ok(authService.register(req));
    }
    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @PostMapping("/login")
    public ApiResponse<IamDtos.AuthToken> login(@Valid @RequestBody IamDtos.LoginRequest req, HttpServletRequest request) {
        return ApiResponse.ok(authService.login(req, request.getRemoteAddr()));
    }
    @GetMapping("/me")
    public ApiResponse<IamDtos.CurrentUser> me() {
        return ApiResponse.ok(authService.me(SecurityUtils.userId()));
    }
}
