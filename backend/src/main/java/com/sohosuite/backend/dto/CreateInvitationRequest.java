package com.sohosuite.backend.dto;

import com.sohosuite.backend.enums.BusinessRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;

public record CreateInvitationRequest(@Email @NotNull String email, @NotNull BusinessRole role) { }
