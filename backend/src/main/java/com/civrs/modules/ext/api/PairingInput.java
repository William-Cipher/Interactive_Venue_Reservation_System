package com.civrs.modules.ext.api;

import jakarta.validation.constraints.*;

public record PairingInput(
    @NotNull @Min(1) Integer currentPeople,
    @NotNull @Min(1) Integer neededPeople,
    @Pattern(regexp = "ANY|BEGINNER|INTERMEDIATE|ADVANCED") String skillLevel,
    @Size(max = 200) String description
) {}
