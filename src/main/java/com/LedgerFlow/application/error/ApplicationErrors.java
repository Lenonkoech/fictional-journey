package com.LedgerFlow.application.error;

import com.LedgerFlow.domain.account.AccountErrors;
import com.LedgerFlow.domain.ledger.LedgerErrors;
import com.LedgerFlow.domain.money.MoneyErrors;
import com.LedgerFlow.domain.transfer.TransferErrors;
import io.vavr.collection.Seq;
import java.util.UUID;

public interface ApplicationErrors {
  record InvalidAccount(Seq<AccountErrors> errors) implements ApplicationErrors {}

  record InvalidTransfer(Seq<TransferErrors> errors) implements ApplicationErrors {}

  record InvalidMoney(Seq<MoneyErrors> errors) implements ApplicationErrors {}

  record InvalidLedger(LedgerErrors error) implements ApplicationErrors {}

  record AccountNotFound(UUID accountId) implements ApplicationErrors {}

  record TransferNotFound(UUID transferId) implements ApplicationErrors {}

  record LedgerNotFound(UUID ledgerId) implements ApplicationErrors {}

  record AccountOperationFailed(AccountErrors error) implements ApplicationErrors {}

  record TransferAlreadyProcessed(String idempotencyKey) implements ApplicationErrors {}

  record IdempotencyConflict(String idempotencyKey) implements ApplicationErrors {}

  record TransferCannotBeReversed(String reason) implements ApplicationErrors {}

  record InvalidIdentifier(UUID identifier) implements ApplicationErrors {}
}
