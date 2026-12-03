package com.sohosuite.backend.dto;

import java.time.Instant;

public record ActivityEventResponse(long id, Long actorUserId, String action, String targetType,
        String targetId, String summary, Instant occurredAt) { }
