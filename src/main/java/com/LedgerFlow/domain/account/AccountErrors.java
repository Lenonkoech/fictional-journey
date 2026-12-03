package com.LedgerFlow.domain.account;

import com.LedgerFlow.util.NamedLogger;

public interface AccountErrors {
  record NameTooLong(String name) implements AccountErrors, NamedLogger {
    public NameTooLong {
      log().warn("Account name cannot exceed 100 chars: {}", name);
    }
  }

  record BlankName() implements AccountErrors, NamedLogger {
    public BlankName {
      log().warn("Account name cannot be blank");
    }
  }

  record MissingCurrency() implements AccountErrors {}
}
