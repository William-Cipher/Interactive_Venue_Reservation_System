package com.civrs.security;

import com.civrs.common.exception.BizException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;


public final class SecurityUtils {
    private SecurityUtils() {}
    public static LoginUser principal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof LoginUser u)) {
            throw new BizException(401, "UNAUTHORIZED", "请先登录");
        }
        if (!u.isEnabled()) throw new BizException(403, "ACCOUNT_DISABLED", "账号已被禁用");
        return u;
    }
    public static long userId() { return principal().getId(); }
    public static boolean hasRole(String role) { return principal().getRoles().contains(role); }
    /** 公开端点可选地带登录态：没有有效登录用户时返回 null。 */
    public static Long optionalUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof LoginUser u) return u.getId();
        return null;
    }
}
