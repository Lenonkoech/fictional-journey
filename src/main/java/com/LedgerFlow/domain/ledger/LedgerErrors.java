package com.LedgerFlow.domain.ledger;

import java.math.BigDecimal;

public interface LedgerErrors {
  record Error(String code, String detail) implements LedgerErrors {}

  static Error missingIdentifier() {
    return new Error("missing_identifier", "The ledger identifier is required");
  }

  static Error missingAccountId() {
    return new Error("missing_account_id", "The account identifier is required");
  }

  static Error missingEntryType() {
    return new Error("missing_entry_type", "The entry type is required");
  }

  static Error missingAmount() {
    return new Error("missing_amount", "The entry amount is required");
  }

  static Error amountMustBePositive(BigDecimal amount) {
    return new Error("amount_must_be_positive", "The entry amount must be positive: " + amount);
  }

  static Error missingReference() {
    return new Error("missing_reference", "The transaction reference is required");
  }

  static Error noEntries() {
    return new Error("no_entries", "A ledger transaction requires entries");
  }

  static Error tooFewEntries() {
    return new Error("too_few_entries", "A ledger transaction requires a debit and a credit");
  }

  static Error mixedCurrencies() {
    return new Error("mixed_currencies", "All entries in a transaction must share a currency");
  }

  static Error unbalanced() {
    return new Error("unbalanced", "Total debits must equal total credits");
  }

  static Error alreadyPosted() {
    return new Error("already_posted", "The ledger transaction is already posted");
  }

  static Error invalidPostingState(LedgerStatus status) {
    return new Error(
        "invalid_posting_state", "Only draft transactions can be posted; current state: " + status);
  }

  static Error notPosted(LedgerStatus status) {
    return new Error(
        "not_posted", "Only posted transactions can be reversed; current state: " + status);
  }

  static Error missingClock() {
    return new Error("missing_clock", "A clock is required");
  }

  record MissingIdentifier() implements LedgerErrors {}
}
