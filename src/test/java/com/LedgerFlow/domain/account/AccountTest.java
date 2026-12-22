package com.LedgerFlow.domain.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.LedgerFlow.domain.money.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Account")
class AccountTest {
  private static final Currency KES = Currency.getInstance("KES");
  private static final Currency USD = Currency.getInstance("USD");
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
  private static final Clock LATER_CLOCK =
      Clock.fixed(Instant.parse("2026-01-02T00:00:00Z"), ZoneOffset.UTC);

  private Account activeAccount() {
    return Account.create("Daily expenses", AccountType.CHECKING, KES, CLOCK).get();
  }

  private Money money(BigDecimal amount) {
    return Money.create(KES, amount).get();
  }

  @Nested
  @DisplayName("Identity")
  class IdentityTests {
    @Test
    void shouldCreateAndGenerateAccountIds() {
      var expected = UUID.randomUUID();

      var created = AccountId.create(expected);
      var generated = AccountId.generate();

      assertThat(created.isValid()).isTrue();
      assertThat(created.get().value()).isEqualTo(expected);
      assertThat(generated.value()).isNotNull();
    }

    @Test
    void shouldRejectMissingAccountId() {
      var result = AccountId.create(null);

      assertThat(result.isInvalid()).isTrue();
      assertThat(result.getError()).isInstanceOf(AccountErrors.MissingAccountId.class);
    }
  }

  @Nested
  @DisplayName("Creation")
  class CreationTests {
    @Test
    void shouldCreateAnActiveAccountWithZeroBalance() {
      var result =
          Account.create(
              "  Daily expenses  ", AccountType.CHECKING, KES, OverdraftPolicy.none(), CLOCK);

      assertThat(result.isValid()).isTrue();
      var account = result.get();
      assertThat(account.id().value()).isNotNull();
      assertThat(account.name()).isEqualTo("Daily expenses");
      assertThat(account.type()).isEqualTo(AccountType.CHECKING);
      assertThat(account.currency()).isEqualTo(KES);
      assertThat(account.balance().isZero()).isTrue();
      assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
      assertThat(account.audit().createdAt()).isEqualTo(CLOCK.instant());
      assertThat(account.audit().updatedAt().isEmpty()).isTrue();
    }

    @Test
    void shouldUseCheckingAndNoOverdraftForTheSimpleFactory() {
      var account = Account.create("Wallet", KES, CLOCK).get();

      assertThat(account.type()).isEqualTo(AccountType.CHECKING);
      assertThat(account.overdraftPolicy()).isEqualTo(OverdraftPolicy.none());
    }

    @Test
    void shouldRejectBlankAndLongNames() {
      var blank = Account.create("  ", KES, CLOCK);
      var tooLong = Account.create("a".repeat(101), KES, CLOCK);

      assertThat(blank.getError()).anyMatch(AccountErrors.BlankName.class::isInstance);
      assertThat(tooLong.getError()).anyMatch(AccountErrors.NameTooLong.class::isInstance);
    }

    @Test
    void shouldAccumulateIndependentCreationErrors() {
      var result = Account.create(null, null, null, null, null);

      assertThat(result.isInvalid()).isTrue();
      assertThat(result.getError())
          .anyMatch(AccountErrors.BlankName.class::isInstance)
          .anyMatch(AccountErrors.MissingAccountType.class::isInstance)
          .anyMatch(AccountErrors.MissingCurrency.class::isInstance)
          .anyMatch(AccountErrors.MissingOverdraftPolicy.class::isInstance)
          .anyMatch(AccountErrors.MissingClock.class::isInstance);
    }
  }

  @Nested
  @DisplayName("Deposits")
  class DepositTests {
    @Test
    void shouldDepositAndPreserveImmutability() {
      var account = activeAccount();

      var result = account.deposit(money(new BigDecimal("125.50")), LATER_CLOCK);

      assertThat(result.isRight()).isTrue();
      assertThat(result.get().balance().getAmount()).isEqualByComparingTo("125.50");
      assertThat(result.get().audit().updatedAt().get()).isEqualTo(LATER_CLOCK.instant());
      assertThat(account.balance().isZero()).isTrue();
      assertThat(account.audit().updatedAt().isEmpty()).isTrue();
    }

    @Test
    void shouldRejectMissingAndNonPositiveDepositAmounts() {
      var account = activeAccount();
      var zero = money(BigDecimal.ZERO);
      var negative = money(BigDecimal.TEN).subtract(money(new BigDecimal("11"))).get();

      assertThat(account.deposit(null, LATER_CLOCK).getLeft())
          .isInstanceOf(AccountErrors.MissingMoney.class);
      assertThat(account.deposit(zero, LATER_CLOCK).getLeft())
          .isInstanceOf(AccountErrors.AmountMustBePositive.class);
      assertThat(account.deposit(negative, LATER_CLOCK).getLeft())
          .isInstanceOf(AccountErrors.AmountMustBePositive.class);
    }

    @Test
    void shouldRejectMissingOperationClock() {
      var account = activeAccount();

      assertThat(account.deposit(money(BigDecimal.ONE), null).getLeft())
          .isInstanceOf(AccountErrors.MissingClock.class);
    }

    @Test
    void shouldRejectDepositInAnotherCurrency() {
      var account = activeAccount();
      var dollars = Money.create(USD, BigDecimal.ONE).get();

      var result = account.deposit(dollars, LATER_CLOCK);

      assertThat(result.isLeft()).isTrue();
      assertThat(result.getLeft())
          .isInstanceOfSatisfying(
              AccountErrors.CurrencyMismatch.class,
              mismatch -> {
                assertThat(mismatch.expected()).isEqualTo("KES");
                assertThat(mismatch.actual()).isEqualTo("USD");
              });
      assertThat(account.balance().isZero()).isTrue();
    }
  }

  @Nested
  @DisplayName("Withdrawals")
  class WithdrawalTests {
    @Test
    void shouldWithdrawAvailableFunds() {
      var account = activeAccount().deposit(money(new BigDecimal("100")), LATER_CLOCK).get();

      var result = account.withdraw(money(new BigDecimal("35.25")), LATER_CLOCK);

      assertThat(result.isRight()).isTrue();
      assertThat(result.get().balance().getAmount()).isEqualByComparingTo("64.75");
      assertThat(account.balance().getAmount()).isEqualByComparingTo("100");
    }

    @Test
    void shouldRejectOverdraftWhenPolicyDoesNotAllowIt() {
      var account = activeAccount().deposit(money(new BigDecimal("10")), LATER_CLOCK).get();

      var result = account.withdraw(money(new BigDecimal("11")), LATER_CLOCK);

      assertThat(result.isLeft()).isTrue();
      assertThat(result.getLeft()).isInstanceOf(AccountErrors.InsufficientFunds.class);
      assertThat(account.balance().getAmount()).isEqualByComparingTo("10");
    }

    @Test
    void shouldPermitWithdrawalWithinOverdraftLimit() {
      var policy = OverdraftPolicy.create(new BigDecimal("50")).get();
      var account =
          Account.create("Overdraft account", AccountType.CHECKING, KES, policy, CLOCK).get();

      var result = account.withdraw(money(new BigDecimal("40")), LATER_CLOCK);

      assertThat(result.isRight()).isTrue();
      assertThat(result.get().balance().getAmount()).isEqualByComparingTo("-40");
      assertThat(result.get().balance().isNegative()).isTrue();
    }

    @Test
    void shouldRejectWithdrawalBeyondOverdraftLimit() {
      var policy = OverdraftPolicy.create(new BigDecimal("50")).get();
      var account =
          Account.create("Overdraft account", AccountType.CHECKING, KES, policy, CLOCK).get();

      var result = account.withdraw(money(new BigDecimal("50.01")), LATER_CLOCK);

      assertThat(result.isLeft()).isTrue();
      assertThat(result.getLeft())
          .isInstanceOfSatisfying(
              AccountErrors.OverdraftLimitExceeded.class,
              error -> assertThat(error.limit()).isEqualByComparingTo("50"));
    }

    @Test
    void shouldRejectInvalidOverdraftLimits() {
      assertThat(OverdraftPolicy.create(null).isInvalid()).isTrue();
      assertThat(OverdraftPolicy.create(new BigDecimal("-0.01")).isInvalid()).isTrue();
    }
  }

  @Nested
  @DisplayName("Lifecycle")
  class LifecycleTests {
    @Test
    void shouldRequireAnActiveAccountForMoneyOperations() {
      var suspended = activeAccount().suspend(LATER_CLOCK).get();

      assertThat(suspended.deposit(money(BigDecimal.ONE), LATER_CLOCK).getLeft())
          .isInstanceOf(AccountErrors.AccountNotActive.class);
      assertThat(suspended.withdraw(money(BigDecimal.ONE), LATER_CLOCK).getLeft())
          .isInstanceOf(AccountErrors.AccountNotActive.class);
    }

    @Test
    void shouldSuspendAndReactivateAnAccount() {
      var account = activeAccount();

      var suspended = account.suspend(LATER_CLOCK).get();
      var reactivated = suspended.activate(LATER_CLOCK).get();

      assertThat(suspended.status()).isEqualTo(AccountStatus.SUSPENDED);
      assertThat(reactivated.status()).isEqualTo(AccountStatus.ACTIVE);
      assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void shouldCloseOnlyAnAccountWithZeroBalance() {
      var funded = activeAccount().deposit(money(BigDecimal.TEN), LATER_CLOCK).get();

      assertThat(funded.close(LATER_CLOCK).getLeft())
          .isInstanceOf(AccountErrors.AccountHasBalance.class);
      var empty = funded.withdraw(money(BigDecimal.TEN), LATER_CLOCK).get();
      var closed = empty.close(LATER_CLOCK).get();
      assertThat(closed.status()).isEqualTo(AccountStatus.INACTIVE);
      assertThat(closed.activate(LATER_CLOCK).getLeft())
          .isInstanceOf(AccountErrors.AccountNotActive.class);
    }
  }
}
