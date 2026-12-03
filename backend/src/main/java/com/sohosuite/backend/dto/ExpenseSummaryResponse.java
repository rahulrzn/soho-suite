package com.sohosuite.backend.dto;

import com.sohosuite.backend.enums.ExpenseCategory;
import java.math.BigDecimal;
import java.util.List;

public record ExpenseSummaryResponse(List<CurrencySummary> currencies) {
    public record CurrencySummary(String currency, BigDecimal total, List<CategoryTotal> categories) { }
    public record CategoryTotal(ExpenseCategory category, BigDecimal total) { }
}
