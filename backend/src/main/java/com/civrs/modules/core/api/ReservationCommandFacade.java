package com.civrs.modules.core.api;




public interface ReservationCommandFacade {
    ReservationSnapshot markCheckedIn(long reservationId, long operatorId, long expectedVersion);
}

