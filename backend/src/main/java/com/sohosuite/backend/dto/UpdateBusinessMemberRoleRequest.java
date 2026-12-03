package com.sohosuite.backend.dto;

import com.sohosuite.backend.enums.BusinessRole;
import jakarta.validation.constraints.NotNull;

public record UpdateBusinessMemberRoleRequest(@NotNull BusinessRole role) {}
