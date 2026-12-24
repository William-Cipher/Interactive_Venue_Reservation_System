package com.civrs.modules.core.reservation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.List;
import java.util.UUID;


@Component
public class ReservationExpiryJob {
    private static final Logger log = LoggerFactory.getLogger(ReservationExpiryJob.class);
    private final ReservationService service;
    private final StringRedisTemplate redis;
    @org.springframework.beans.factory.annotation.Value("${app.redis-enabled}")
    private boolean redisEnabled;

    public ReservationExpiryJob(ReservationService service, StringRedisTemplate redis) { this.service = service; this.redis = redis; }

    @Scheduled(fixedDelayString = "${app.reservation-expiry-delay-ms:30000}")
    public void run() {
        String key = "lock:job:reservation-expire";
        String token = UUID.randomUUID().toString();
        boolean locked = false;
        try {
            if (redisEnabled) {
                locked = Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, token, Duration.ofSeconds(55)));
                if (!locked) return;
            }
        } catch (Exception e) {
            log.debug("Redis unavailable for expiry job lock; running single-instance tick");
        }
        try {
            for (Long id : service.expiryCandidates()) {
                try { service.expireOne(id); } catch (Exception e) { log.warn("Expire reservation {} failed: {}", id, e.getMessage()); }
            }
        } finally {
            if (locked) {
                try {
                    DefaultRedisScript<Long> script = new DefaultRedisScript<>("if redis.call('get',KEYS[1])==ARGV[1] then return redis.call('del',KEYS[1]) else return 0 end", Long.class);
                    redis.execute(script, List.of(key), token);
                } catch (Exception ignored) {}
            }
        }
    }
}
