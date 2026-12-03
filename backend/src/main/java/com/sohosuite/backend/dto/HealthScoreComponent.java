package com.sohosuite.backend.dto;

import com.sohosuite.backend.enums.MetricStatus;

public record HealthScoreComponent(String name, int weightPercent, MetricStatus inputStatus,
        Integer score, String formula, String reason) { }
