package com.LedgerFlow.domain.ledger;

public enum EntryType {
  DEBIT,
  CREDIT;

  public EntryType opposite() {
    return this == DEBIT ? CREDIT : DEBIT;
  }
}
