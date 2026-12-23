package com.civrs.modules.core.api;




public interface VenueAccessFacade {
    VenueScope scopeOf(long operatorId);
    void assertCanManage(long operatorId, long venueId);
}

