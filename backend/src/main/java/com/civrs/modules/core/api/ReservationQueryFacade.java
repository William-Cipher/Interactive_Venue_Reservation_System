package com.civrs.modules.core.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;


public interface ReservationQueryFacade {
    Optional<ReservationSnapshot> findSnapshot(long reservationId);
    List<ReservationSnapshot> findSnapshotsByIds(Collection<Long> ids);
}

