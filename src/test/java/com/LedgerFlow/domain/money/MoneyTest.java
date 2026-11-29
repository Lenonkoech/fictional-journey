package com.LedgerFlow.domain.money;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

import static org.assertj.core.api.Assertions.assertThat;

class MoneyTest {

  private final Currency KES = Currency.getInstance("KES");
  private final Currency USD = Currency.getInstance("USD");

  @Nested
  @DisplayName("Validation")
  class ValidationsTest {

    @Test
    @DisplayName("validate correct Currency and amount")
    void shouldValidateCorrectCurrencyAndAmount() {
      var result = Money.create(KES, BigDecimal.valueOf(1000));
      assertThat(result.isValid()).isTrue();
      assertThat(result.get().getCurrency()).isEqualTo(KES);
      assertThat(result.get().getAmount()).isEqualByComparingTo("1000");
    }

    @Test
    @DisplayName("reject missing amount")
    void shouldRejectMissingAmount() {
      var result = Money.create(KES, null);
      assertThat(result.isInvalid()).isTrue();
      assertThat(result.getError()).anyMatch(error -> error instanceof MoneyErrors.MissingAmount);
    }

    @Test
    @DisplayName("reject negative amount")
    void shouldRejectNegativeAmount() {
      var result = Money.create(KES, BigDecimal.valueOf(-100.00));
      assertThat(result.isInvalid()).isTrue();
      assertThat(result.getError()).anyMatch(error -> error instanceof MoneyErrors.NegativeAmount);
    }

    @Test
    @DisplayName("reject missing Currency")
    void shouldRejectMissingCurrency() {
      var result = Money.create(null, BigDecimal.valueOf(1000));
      assertThat(result.isInvalid()).isTrue();
      assertThat(result.getError()).anyMatch(error -> error instanceof MoneyErrors.MissingCurrency);
    }

    @Test
    @DisplayName("reject amount and currency when both are missing")
    void shouldRejectAmountAndCurrencyWhenBothAreMissing() {
      var result = Money.create(null, null);

      assertThat(result.isInvalid()).isTrue();
      assertThat(result.getError())
          .anyMatch(error -> error instanceof MoneyErrors.MissingAmount)
          .anyMatch(error -> error instanceof MoneyErrors.MissingCurrency);
    }

    @Test
    @DisplayName("accept a zero amount")
    void shouldAcceptZeroAmount() {
      var result = Money.create(KES, BigDecimal.ZERO);

      assertThat(result.isValid()).isTrue();
      assertThat(result.get().isZero()).isTrue();
      assertThat(result.get().isPositive()).isFalse();
      assertThat(result.get().isNegative()).isFalse();
    }
  }

  @Nested
  @DisplayName("State")
  class StateTest {

    @Test
    @DisplayName("identify positive, zero, and negative money")
    void shouldIdentifyMoneyState() {
      var positive = Money.create(KES, new BigDecimal("10")).get();
      var zero = Money.create(KES, BigDecimal.ZERO).get();
      var negative =
          positive.subtract(Money.create(KES, new BigDecimal("11")).get()).get();

      assertThat(positive.isPositive()).isTrue();
      assertThat(positive.isZero()).isFalse();
      assertThat(positive.isNegative()).isFalse();

      assertThat(zero.isPositive()).isFalse();
      assertThat(zero.isZero()).isTrue();
      assertThat(zero.isNegative()).isFalse();

      assertThat(negative.isPositive()).isFalse();
      assertThat(negative.isZero()).isFalse();
      assertThat(negative.isNegative()).isTrue();
    }
  }

  @Nested
  @DisplayName("Arithmetic")
  class ArithmeticTest {

    @Test
    @DisplayName("add money in the same currency")
    void shouldAddMoneyInSameCurrency() {
      var left = Money.create(KES, new BigDecimal("250.50")).get();
      var right = Money.create(KES, new BigDecimal("749.50")).get();

      var result = left.add(right);

      assertThat(result.isRight()).isTrue();
      assertThat(result.get().getAmount()).isEqualByComparingTo("1000.00");
      assertThat(result.get().getCurrency()).isEqualTo(KES);
    }

    @Test
    @DisplayName("subtract money in the same currency")
    void shouldSubtractMoneyInSameCurrency() {
      var left = Money.create(KES, new BigDecimal("1000")).get();
      var right = Money.create(KES, new BigDecimal("275")).get();

      var result = left.subtract(right);

      assertThat(result.isRight()).isTrue();
      assertThat(result.get().getAmount()).isEqualByComparingTo("725");
    }

    @Test
    @DisplayName("reject add for mismatched currencies")
    void shouldRejectAddForMismatchedCurrencies() {
      var left = Money.create(KES, new BigDecimal("100")).get();
      var right = Money.create(USD, new BigDecimal("100")).get();
      var result = left.add(right);
      assertThat(result.isLeft()).isTrue();
      assertThat(result.getLeft())
          .isInstanceOfSatisfying(
              MoneyErrors.CurrencyMismatch.class,
              mismatch -> {
                assertThat(mismatch.Expected()).isEqualTo("KES");
                assertThat(mismatch.Actual()).isEqualTo("USD");
              });
    }

    @Test
    @DisplayName("reject subtract for mismatched currencies")
    void shouldRejectSubtractForMismatchedCurrencies() {
      var left = Money.create(KES, new BigDecimal("100")).get();
      var right = Money.create(USD, new BigDecimal("100")).get();

      var result = left.subtract(right);

      assertThat(result.isLeft()).isTrue();
      assertThat(result.getLeft()).isInstanceOf(MoneyErrors.CurrencyMismatch.class);
    }
  }

  @Nested
  @DisplayName("Comparison")
  class ComparisonTest {

    @Test
    void shouldCompareSameCurrencyAmounts() {
      var left = Money.create(KES, new BigDecimal("100")).get();
      var equal = Money.create(KES, new BigDecimal("100.0")).get();
      var greater = Money.create(KES, new BigDecimal("101")).get();

      assertThat(left.compareTo(equal).get()).isZero();
      assertThat(left.compareTo(greater).get()).isNegative();
      assertThat(greater.compareTo(left).get()).isPositive();
    }

    @Test
    void shouldRejectComparisonAcrossCurrencies() {
      var kes = Money.create(KES, new BigDecimal("100")).get();
      var usd = Money.create(USD, new BigDecimal("100")).get();

      var result = kes.compareTo(usd);

      assertThat(result.isLeft()).isTrue();
      assertThat(result.getLeft()).isInstanceOf(MoneyErrors.CurrencyMismatch.class);
    }
  }

  @Nested
  @DisplayName("Conversion")
  class ConversionTest {

    @Test
    @DisplayName("convert from the exchange base currency")
    void shouldConvertMoney() {
      var money = Money.create(USD, new BigDecimal("10.00")).get();
      var exchangeRate =
          new ExchangeRate(USD, KES, new BigDecimal("129.456"));

      var result = money.convertTo(exchangeRate);

      assertThat(result.isRight()).isTrue();
      assertThat(result.get().getCurrency()).isEqualTo(KES);
      assertThat(result.get().getAmount()).isEqualByComparingTo("1294.56");
      assertThat(result.get().getAmount().scale())
          .isEqualTo(KES.getDefaultFractionDigits());
    }

    @Test
    @DisplayName("round converted amounts using HALF_UP")
    void shouldRoundConvertedAmountUsingHalfUp() {
      var money = Money.create(USD, new BigDecimal("1")).get();
      var exchangeRate = new ExchangeRate(USD, KES, new BigDecimal("1.005"));

      var result = money.convertTo(exchangeRate);

      assertThat(result.isRight()).isTrue();
      assertThat(result.get().getAmount().setScale(2, RoundingMode.HALF_UP))
          .isEqualByComparingTo("1.01");
    }

    @Test
    @DisplayName("reject conversion from a mismatched base currency")
    void shouldRejectMismatchedConversionBaseCurrency() {
      var money = Money.create(USD, new BigDecimal("10")).get();
      var exchangeRate = new ExchangeRate(KES, USD, new BigDecimal("0.0077"));

      var result = money.convertTo(exchangeRate);

      assertThat(result.isLeft()).isTrue();
      assertThat(result.getLeft())
          .isInstanceOfSatisfying(
              MoneyErrors.CurrencyMismatch.class,
              mismatch -> {
                assertThat(mismatch.Expected()).isEqualTo("KES");
                assertThat(mismatch.Actual()).isEqualTo("USD");
              });
    }
  }
}
