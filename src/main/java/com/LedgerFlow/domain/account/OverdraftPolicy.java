package com.LedgerFlow.domain.account;

import com.LedgerFlow.domain.money.Money;
import io.vavr.control.Validation;
import java.math.BigDecimal;
import java.util.Objects;

public final class OverdraftPolicy {
  private final BigDecimal limit;

  private OverdraftPolicy(BigDecimal limit) {
    this.limit = limit;
  }

  public BigDecimal limit() {
    return limit;
  }

  public static OverdraftPolicy none() {
    return new OverdraftPolicy(BigDecimal.ZERO);
  }

  public static Validation<AccountErrors, OverdraftPolicy> create(BigDecimal limit) {
    if (limit == null || limit.signum() < 0) {
      return Validation.invalid(new AccountErrors.InvalidOverdraftLimit(limit));
    }
    return Validation.valid(new OverdraftPolicy(limit));
  }

  public boolean permits(Money balance) {
    if (!balance.isNegative()) {
      return true;
    }
    return balance.getAmount().negate().compareTo(limit) <= 0;
  }

  @Override
  public boolean equals(Object other) {
    return this == other
        || other instanceof OverdraftPolicy policy && limit.compareTo(policy.limit) == 0;
  }

  @Override
  public int hashCode() {
    return Objects.hash(limit.stripTrailingZeros());
  }
}
