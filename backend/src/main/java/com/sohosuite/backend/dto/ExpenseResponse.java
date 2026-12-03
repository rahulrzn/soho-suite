package com.sohosuite.backend.dto;

import com.sohosuite.backend.enums.ExpenseCategory;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ExpenseResponse(long id, LocalDate expenseDate, BigDecimal amount, String currency,
        ExpenseCategory category, String description, String reference, Long createdBy, Instant createdAt, Instant updatedAt) { }
