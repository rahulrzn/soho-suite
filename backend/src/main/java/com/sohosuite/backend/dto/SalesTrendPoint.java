package com.sohosuite.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SalesTrendPoint(LocalDate date, BigDecimal salesAmount) {}
