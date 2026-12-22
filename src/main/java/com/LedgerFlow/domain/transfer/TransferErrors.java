package com.LedgerFlow.domain.transfer;

import java.math.BigDecimal;

public interface TransferErrors {
  record MissingTransferId() implements TransferErrors {}

  record MissingIdempotencyKey() implements TransferErrors {}

  record IdempotencyKeyTooLong(int maximum) implements TransferErrors {}

  record MissingAccountId() implements TransferErrors {}

  record SameAccount() implements TransferErrors {}

  record MissingAmount() implements TransferErrors {}

  record AmountMustBePositive(BigDecimal amount) implements TransferErrors {}

  record MissingClock() implements TransferErrors {}

  record MissingLedgerTransactionId() implements TransferErrors {}

  record InvalidTransition(TransferStatus current, TransferStatus target)
      implements TransferErrors {}
}
