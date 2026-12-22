package com.LedgerFlow.api.dto;

import com.LedgerFlow.domain.account.Account;
import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
    UUID id,
    String name,
    String type,
    String currency,
    MoneyResponse balance,
    String status,
    Instant createdAt) {
  public static AccountResponse from(Account account) {
    return new AccountResponse(
        account.id().value(),
        account.name(),
        account.type().name(),
        account.currency().getCurrencyCode(),
        MoneyResponse.from(account.balance()),
        account.status().name(),
        account.audit().createdAt());
  }
}
