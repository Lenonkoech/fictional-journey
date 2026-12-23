package com.LedgerFlow.api.dto;

import com.LedgerFlow.domain.ledger.LedgerId;
import com.LedgerFlow.domain.transfer.Transfer;
import java.time.Instant;
import java.util.UUID;

public record TransferResponse(
    UUID id,
    String idempotencyKey,
    UUID sourceAccountId,
    UUID destinationAccountId,
    MoneyResponse amount,
    String status,
    UUID ledgerTransactionId,
    Instant createdAt,
    Instant updatedAt) {
  public static TransferResponse from(Transfer transfer) {
    return new TransferResponse(
        transfer.id().value(),
        transfer.idempotencyKey(),
        transfer.sourceAccountId().value(),
        transfer.destinationAccountId().value(),
        MoneyResponse.from(transfer.amount()),
        transfer.status().name(),
        transfer.ledgerTransactionId().map(LedgerId::value).getOrNull(),
        transfer.audit().createdAt(),
        transfer.audit().updatedAt().getOrNull());
  }
}
