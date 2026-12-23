package com.civrs.modules.core.api;

import java.util.Set;


public record VenueScope(boolean all, Set<Long> venueIds) {}

