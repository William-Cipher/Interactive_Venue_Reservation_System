package com.civrs.modules.core.event;

import com.civrs.common.event.EventMeta;

public record ReservationRejectedEvent(EventMeta meta, Long reservationId, Long userId, Long venueId, String reason) {}

