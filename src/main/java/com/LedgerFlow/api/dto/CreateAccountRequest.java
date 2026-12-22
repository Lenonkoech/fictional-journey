package com.LedgerFlow.api.dto;

import com.LedgerFlow.domain.account.AccountType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Currency;

public record CreateAccountRequest(
    @NotBlank @Size(max = 100) String name,
    AccountType type,
    @NotNull Currency currency,
    @DecimalMin("0") BigDecimal overdraftLimit) {}
