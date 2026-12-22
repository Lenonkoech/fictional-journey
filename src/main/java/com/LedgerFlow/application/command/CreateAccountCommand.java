package com.LedgerFlow.application.command;

import com.LedgerFlow.domain.account.AccountType;
import java.math.BigDecimal;
import java.util.Currency;

public record CreateAccountCommand(
    String name, AccountType type, Currency currency, BigDecimal overdraftLimit) {}
