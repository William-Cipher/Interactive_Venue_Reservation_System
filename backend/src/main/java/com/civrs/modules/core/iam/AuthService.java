package com.civrs.modules.core.iam;

import com.civrs.modules.core.iam.IamDtos;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.civrs.common.exception.BizException;
import com.civrs.common.exception.FieldErrorItem;
import com.civrs.common.util.TimeUtil;
import com.civrs.security.JwtService;
import com.civrs.security.LoginRateLimiter;
import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class AuthService {
    private static final Pattern PWD_RULE = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{8,64}$");
    private final UserAccountMapper userMapper;
    private final UserRoleMapper roleMapper;
    private final PasswordEncoder encoder;
    private final JwtService jwtService;
    private final LoginRateLimiter rateLimiter;

    public AuthService(UserAccountMapper userMapper, UserRoleMapper roleMapper, PasswordEncoder encoder,
                       JwtService jwtService, LoginRateLimiter rateLimiter) {
        this.userMapper = userMapper; this.roleMapper = roleMapper; this.encoder = encoder;
        this.jwtService = jwtService; this.rateLimiter = rateLimiter;
    }

    @Transactional
    public IamDtos.AuthToken register(IamDtos.RegisterRequest req) {
        if (!PWD_RULE.matcher(req.password()).matches() || req.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new BizException(400, "VALIDATION_FAILED", "密码须为 8-64 位且同时包含字母和数字，UTF-8 编码最多 72 字节",
                    List.of(new FieldErrorItem("password", "至少 8 位，需包含字母和数字")));
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<UserAccount>().eq(UserAccount::getAccount, req.account())) > 0) {
            throw BizException.conflict("ACCOUNT_ALREADY_EXISTS", "账号已存在");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<UserAccount>().eq(UserAccount::getCampusId, req.campusId())) > 0) {
            throw BizException.conflict("CAMPUS_ID_ALREADY_EXISTS", "学号/工号已被使用");
        }
        LocalDateTime now = TimeUtil.now();
        UserAccount u = new UserAccount();
        u.setAccount(req.account()); u.setPasswordHash(encoder.encode(req.password())); u.setName(req.name().trim());
        u.setCampusId(req.campusId()); u.setCampusIdentity(req.campusIdentity()); u.setStatus("ACTIVE");
        u.setVersion(0); u.setCreatedAt(now); u.setUpdatedAt(now);
        try { userMapper.insert(u); } catch (DuplicateKeyException e) {
            throw BizException.conflict("ACCOUNT_ALREADY_EXISTS", "账号或学号已存在");
        }
        roleMapper.insertRole(u.getId(), "USER");
        return buildToken(userMapper.selectById(u.getId()));
    }

    public IamDtos.AuthToken login(IamDtos.LoginRequest req, String ip) {
        rateLimiter.assertAllowed(req.account(), ip);
        UserAccount u = userMapper.selectOne(new LambdaQueryWrapper<UserAccount>().eq(UserAccount::getAccount, req.account()));
        if (u == null || req.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72 || !encoder.matches(req.password(), u.getPasswordHash())) {
            rateLimiter.onFailure(req.account(), ip);
            throw new BizException(401, "BAD_CREDENTIALS", "账号或密码错误");
        }
        if (!"ACTIVE".equals(u.getStatus())) throw BizException.forbidden("ACCOUNT_DISABLED", "账号已被禁用，请联系管理员");
        rateLimiter.onSuccess(req.account(), ip);
        return buildToken(u);
    }

    public IamDtos.CurrentUser me(long userId) {
        UserAccount u = userMapper.selectById(userId);
        if (u == null) throw new BizException(401, "UNAUTHORIZED", "用户不存在");
        if (!"ACTIVE".equals(u.getStatus())) throw BizException.forbidden("ACCOUNT_DISABLED", "账号已被禁用");
        return toCurrent(u);
    }

    public IamDtos.AuthToken buildToken(UserAccount u) {
        List<String> roles = roleMapper.selectRoles(u.getId());
        return new IamDtos.AuthToken(jwtService.createToken(u.getId(), roles), "Bearer", jwtService.getExpireSeconds(), toCurrent(u, roles));
    }
    public IamDtos.CurrentUser toCurrent(UserAccount u) { return toCurrent(u, roleMapper.selectRoles(u.getId())); }
    private IamDtos.CurrentUser toCurrent(UserAccount u, List<String> roles) {
        return new IamDtos.CurrentUser(String.valueOf(u.getId()), u.getAccount(), u.getName(), u.getCampusId(), u.getCampusIdentity(), roles, u.getStatus());
    }
}
