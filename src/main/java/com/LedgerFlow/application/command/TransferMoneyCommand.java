package com.LedgerFlow.application.command;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.UUID;

public record TransferMoneyCommand(
    String idempotencyKey,
    UUID sourceAccountId,
    UUID destinationAccountId,
    Currency currency,
    BigDecimal amount) {}
