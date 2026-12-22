package com.LedgerFlow.domain.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import com.LedgerFlow.domain.account.AccountId;
import com.LedgerFlow.domain.money.Money;
import io.vavr.collection.List;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class LedgerTransactionTest {
  private static final Currency KES = Currency.getInstance("KES");
  private static final Currency USD = Currency.getInstance("USD");
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

  @Test
  void postsOnlyBalancedDoubleEntryTransactions() {
    LedgerTransaction transaction = transaction(KES, "5", "5");

    var posted = transaction.post(CLOCK);

    assertThat(posted.isRight()).isTrue();
    assertThat(posted.get().status()).isEqualTo(LedgerStatus.POSTED);
  }

  @Test
  void rejectsUnbalancedTransactions() {
    var transaction = transaction(KES, "5", "4");

    var result = transaction.post(CLOCK);

    assertThat(result.getLeft())
        .isInstanceOfSatisfying(
            LedgerErrors.Error.class, error -> assertThat(error.code()).isEqualTo("unbalanced"));
  }

  @Test
  void rejectsMixedCurrencies() {
    Money dollars = Money.create(USD, BigDecimal.TEN).get();
    LedgerEntry debit =
        LedgerEntry.create(AccountId.generate(), EntryType.DEBIT, dollars, "debit", CLOCK).get();
    LedgerEntry credit = transaction(KES, "10", "10").entries().last();

    var result = LedgerTransaction.create("mixed", List.of(debit, credit), CLOCK).get().post(CLOCK);

    assertThat(result.getLeft())
        .isInstanceOfSatisfying(
            LedgerErrors.Error.class,
            error -> assertThat(error.code()).isEqualTo("mixed_currencies"));
  }

  @Test
  void reversalUsesOppositeEntriesAndRetainsTheOriginalAsHistory() {
    LedgerTransaction posted = transaction(KES, "25", "25").post(CLOCK).get();

    var reversal = posted.reverse(CLOCK).get();

    assertThat(reversal.original().status()).isEqualTo(LedgerStatus.REVERSED);
    assertThat(reversal.reversal().status()).isEqualTo(LedgerStatus.POSTED);
    assertThat(reversal.reversal().reversalOf()).contains(posted.id());
    assertThat(reversal.reversal().entries().map(LedgerEntry::type))
        .containsExactly(EntryType.CREDIT, EntryType.DEBIT);
    assertThat(reversal.reversal().post(CLOCK).getLeft())
        .isInstanceOfSatisfying(
            LedgerErrors.Error.class,
            error -> assertThat(error.code()).isEqualTo("invalid_posting_state"));
  }

  private LedgerTransaction transaction(Currency currency, String debit, String credit) {
    LedgerEntry debitEntry =
        LedgerEntry.create(
                AccountId.generate(),
                EntryType.DEBIT,
                Money.create(currency, new BigDecimal(debit)).get(),
                "debit",
                CLOCK)
            .get();
    LedgerEntry creditEntry =
        LedgerEntry.create(
                AccountId.generate(),
                EntryType.CREDIT,
                Money.create(currency, new BigDecimal(credit)).get(),
                "credit",
                CLOCK)
            .get();
    return LedgerTransaction.create("reference", List.of(debitEntry, creditEntry), CLOCK).get();
  }
}
