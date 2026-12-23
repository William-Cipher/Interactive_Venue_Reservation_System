package com.civrs.modules.core.event;

import com.civrs.common.event.EventMeta;

public record ReservationApprovedEvent(EventMeta meta, Long reservationId, Long userId, Long venueId, Long operatorId) {}

