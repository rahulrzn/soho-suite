package com.sohosuite.backend.dto;

import com.sohosuite.backend.enums.BusinessRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AddBusinessMemberRequest(@NotNull @Positive Long userId, @NotNull BusinessRole role) {}
