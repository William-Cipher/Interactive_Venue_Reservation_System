package com.civrs.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import java.time.Duration;
import com.civrs.common.exception.BizException;


@Component
public class LoginRateLimiter {
    private static final Logger log = LoggerFactory.getLogger(LoginRateLimiter.class);
    private final StringRedisTemplate redis;
    @org.springframework.beans.factory.annotation.Value("${app.redis-enabled}")
    private boolean redisEnabled;

    public LoginRateLimiter(StringRedisTemplate redis) { this.redis = redis; }

    public void assertAllowed(String account, String ip) {
        if (!redisEnabled) return;
        try {
            String val = redis.opsForValue().get(key(account, ip));
            if (val != null && Long.parseLong(val) >= 5) {
                throw new BizException(429, "LOGIN_RATE_LIMITED", "登录失败次数过多，请 10 分钟后再试");
            }
        } catch (BizException e) { throw e; }
        catch (Exception e) { log.warn("Redis rate limit unavailable, fail-open: {}", e.getMessage()); }
    }
    public void onFailure(String account, String ip) {
        if (!redisEnabled) return;
        try {
            String k = key(account, ip);
            Long count = redis.opsForValue().increment(k);
            if (count != null && count == 1) redis.expire(k, Duration.ofMinutes(10));
        } catch (Exception e) { log.warn("Redis rate limit counter failed: {}", e.getMessage()); }
    }
    public void onSuccess(String account, String ip) {
        if (!redisEnabled) return;
        try { redis.delete(key(account, ip)); } catch (Exception ignored) {}
    }
    private String key(String account, String ip) { return "rl:login:" + ip + ":" + account; }
}
