package com.civrs.modules.core.event;

import com.civrs.common.event.EventMeta;

public record WaitlistPromotedEvent(EventMeta meta, Long waitlistId, Long userId, Long reservationId, Long venueId) {}
