package com.civrs.modules.core.iam;

import jakarta.validation.constraints.*;
import java.util.List;

public final class IamDtos {
    private IamDtos() {}
    public record RegisterRequest(
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_]{4,32}$", message = "账号须为 4-32 位字母数字下划线") String account,
        @NotBlank @Size(min = 8, max = 64) String password,
        @NotBlank @Size(max = 32) String name,
        @NotBlank @Size(max = 32) String campusId,
        @NotBlank @Pattern(regexp = "STUDENT|TEACHER") String campusIdentity
    ) {}
    public record LoginRequest(@NotBlank @Size(max = 32) String account, @NotBlank @Size(max = 64) String password) {}
    public record CurrentUser(String id, String account, String name, String campusId, String campusIdentity, List<String> roles, String status) {}
    public record AuthToken(String accessToken, String tokenType, long expiresIn, CurrentUser user) {}
    public record UserAdminVO(String id, String account, String name, String campusId, String campusIdentity, List<String> roles, String status, Integer version, String createdAt) {}
    public record StatusPatch(@NotBlank @Pattern(regexp = "ACTIVE|DISABLED") String status, @NotNull Integer version) {}
    public record RolesPut(@NotEmpty List<@NotNull @Pattern(regexp = "USER|VENUE_ADMIN|SYSTEM_ADMIN") String> roles, @NotNull Integer version) {}
}
