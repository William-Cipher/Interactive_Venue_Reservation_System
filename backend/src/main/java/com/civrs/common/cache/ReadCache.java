package com.civrs.common.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Short-lived read models only. A slow reader fills the old revision after a concurrent write. */
@Component
public class ReadCache {
    public enum Group { VENUES, POPULAR }
    private static final Logger log = LoggerFactory.getLogger(ReadCache.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;

    public ReadCache(StringRedisTemplate redis, ObjectMapper json, @Value("${app.redis-enabled}") boolean enabled) {
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
    }

    public <T> T get(Group group, String key, TypeReference<T> type, Supplier<T> load) {
        if (!enabled) return load.get();
        String entry;
        try {
            String prefix = "civrs:cache:" + group;
            String revision = redis.opsForValue().get(prefix);
            entry = prefix + ":" + revision + ":" + key;
            String value = redis.opsForValue().get(entry);
            if (value != null) return json.readValue(value, type);
        } catch (Exception e) {
            log.debug("Read cache unavailable, using MySQL", e);
            return load.get();
        }
        T result = load.get();
        try {
            redis.opsForValue().set(entry, json.writeValueAsString(result), Duration.ofSeconds(30));
        } catch (Exception e) {
            log.debug("Read cache fill skipped", e);
        }
        return result;
    }

    public void invalidate(Group group) {
        if (!enabled) return;
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            advance(group);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { advance(group); }
        });
    }

    private void advance(Group group) {
        try {
            redis.opsForValue().increment("civrs:cache:" + group);
        } catch (Exception e) {
            log.debug("Read cache invalidation skipped, entries will expire", e);
        }
    }
}
