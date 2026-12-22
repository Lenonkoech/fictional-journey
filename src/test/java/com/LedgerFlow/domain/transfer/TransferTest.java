package com.LedgerFlow.domain.transfer;

import static org.assertj.core.api.Assertions.assertThat;

import com.LedgerFlow.domain.account.AccountId;
import com.LedgerFlow.domain.ledger.LedgerId;
import com.LedgerFlow.domain.money.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class TransferTest {
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
  private static final Currency KES = Currency.getInstance("KES");

  @Test
  void followsItsLifecycleWithoutMutatingEarlierValues() {
    Transfer pending = transfer("key-1");

    Transfer posted = pending.post(LedgerId.generate(), CLOCK).get();
    Transfer reversed = posted.reverse(CLOCK).get();

    assertThat(pending.status()).isEqualTo(TransferStatus.PENDING);
    assertThat(posted.status()).isEqualTo(TransferStatus.POSTED);
    assertThat(reversed.status()).isEqualTo(TransferStatus.REVERSED);
  }

  @Test
  void rejectsPostingFromAnInvalidStateAndKeepsFailureReasons() {
    Transfer failed = transfer("key-2").fail("insufficient funds", CLOCK).get();

    assertThat(failed.status()).isEqualTo(TransferStatus.FAILED);
    assertThat(failed.failureReason()).contains("insufficient funds");
    assertThat(failed.post(LedgerId.generate(), CLOCK).getLeft())
        .isInstanceOf(TransferErrors.InvalidTransition.class);
  }

  @Test
  void idempotencyComparisonIncludesAllFinancialInputs() {
    Transfer transfer = transfer("key-3");
    Money same = Money.create(KES, new BigDecimal("12.50")).get();

    assertThat(
            transfer.matches(
                transfer.sourceAccountId(), transfer.destinationAccountId(), same, "key-3"))
        .isTrue();
    assertThat(
            transfer.matches(
                transfer.destinationAccountId(), transfer.sourceAccountId(), same, "key-3"))
        .isFalse();
  }

  @Test
  void rejectsSelfTransfer() {
    AccountId accountId = AccountId.generate();

    var result =
        Transfer.create(
            "key-4", accountId, accountId, Money.create(KES, BigDecimal.ONE).get(), CLOCK);

    assertThat(result.getError()).anyMatch(TransferErrors.SameAccount.class::isInstance);
  }

  private Transfer transfer(String key) {
    return Transfer.create(
            key,
            AccountId.generate(),
            AccountId.generate(),
            Money.create(KES, new BigDecimal("12.50")).get(),
            CLOCK)
        .get();
  }
}
