package com.LedgerFlow.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record AccountMoneyRequest(@NotNull @Positive BigDecimal amount) {}
