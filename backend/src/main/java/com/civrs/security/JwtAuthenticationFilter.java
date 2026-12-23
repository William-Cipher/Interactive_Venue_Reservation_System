package com.civrs.security;

import com.civrs.modules.core.iam.UserAccount;
import com.civrs.modules.core.iam.UserAccountMapper;
import com.civrs.modules.core.iam.UserRoleMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;


@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserAccountMapper userMapper;
    private final UserRoleMapper roleMapper;

    public JwtAuthenticationFilter(JwtService jwtService, UserAccountMapper userMapper, UserRoleMapper roleMapper) {
        this.jwtService = jwtService; this.userMapper = userMapper; this.roleMapper = roleMapper;
    }
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ") && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                long userId = jwtService.parseUserId(header.substring(7).trim());
                UserAccount u = userMapper.selectById(userId);
                if (u != null && "ACTIVE".equals(u.getStatus())) {
                    Set<String> roles = new HashSet<>(roleMapper.selectRoles(u.getId()));
                    LoginUser principal = new LoginUser(u.getId(), u.getAccount(), u.getPasswordHash(), u.getName(), roles, true);
                    var auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}

