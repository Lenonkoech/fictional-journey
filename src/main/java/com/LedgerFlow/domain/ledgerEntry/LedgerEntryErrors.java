package com.LedgerFlow.domain.ledgerEntry;

public interface LedgerEntryErrors {
  record MissingAccountId() implements LedgerEntryErrors {}

  record MissingTransactionType() implements LedgerEntryErrors {}
}
