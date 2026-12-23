package com.civrs.modules.ext.api;

import java.util.Collection;
import java.util.Map;
import java.util.Set;


public interface ReviewQueryFacade {
    Map<Long, RatingSummary> summarizeByVenueIds(Collection<Long> venueIds);
    Set<Long> findReviewedReservationIds(Collection<Long> reservationIds);
}

