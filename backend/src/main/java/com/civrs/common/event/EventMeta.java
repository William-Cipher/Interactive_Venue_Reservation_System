package com.civrs.common.event;

import com.civrs.common.util.TimeUtil;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.slf4j.MDC;


public record EventMeta(UUID eventId, OffsetDateTime occurredAt, String traceId) {
    public static EventMeta now() {
        String trace = MDC.get("traceId");
        return new EventMeta(UUID.randomUUID(), OffsetDateTime.now(TimeUtil.ZONE), trace == null ? UUID.randomUUID().toString() : trace);
    }
}

