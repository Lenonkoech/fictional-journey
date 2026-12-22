package com.LedgerFlow.application.command;

import java.math.BigDecimal;
import java.util.UUID;

public record AccountMoneyCommand(UUID accountId, BigDecimal amount) {}
