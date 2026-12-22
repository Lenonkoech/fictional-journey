package com.LedgerFlow.domain.money;

import io.vavr.collection.Seq;
import io.vavr.control.Either;
import io.vavr.control.Option;
import io.vavr.control.Validation;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

public final class Money {
  private final Currency currency;
  private final BigDecimal amount;

  private Money(BigDecimal amount, Currency currency) {
    this.currency = currency;
    this.amount = amount;
  }

  public Currency getCurrency() {
    return currency;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  // Validates that amount input is not a negative value or null
  public static Validation<MoneyErrors, BigDecimal> validateAmount(BigDecimal amount) {
    return Option.of(amount)
        .toValidation((MoneyErrors) new MoneyErrors.MissingAmount())
        .flatMap(value ->
            value.signum() < 0
                ? Validation.invalid(new MoneyErrors.NegativeAmount(value))
                : Validation.valid(value));
  }

  // Checks that currency value is not null
  public static Validation<MoneyErrors, Currency> validateCurrency(Currency currency) {
    return Option.of(currency).toValidation(new MoneyErrors.MissingCurrency());
  }

  // Checks that currency values match. Prevents performing operations on mismatched currencies
  public static Validation<MoneyErrors, Currency> ensureSameCurrency(
      Currency expected, Currency actual) {
    return validateCurrency(expected)
        .flatMap(expectedCurrency ->
            validateCurrency(actual)
                .flatMap(actualCurrency ->
                    expectedCurrency.equals(actualCurrency)
                        ? Validation.valid(actualCurrency)
                        : Validation.invalid(
                            new MoneyErrors.CurrencyMismatch(
                                expectedCurrency.toString(), actualCurrency.toString()))));
  }

  public boolean isPositive() {
    return amount.signum() > 0;
  }

  public boolean isZero() {
    return amount.signum() == 0;
  }

  public boolean isNegative() {
    return amount.signum() < 0;
  }

  //  Used to construct money if both validations succeed
  public static Validation<Seq<MoneyErrors>, Money> create(Currency currency, BigDecimal amount) {
    return Validation.combine(validateAmount(amount), validateCurrency(currency)).ap(Money::new);
  }

  public static Validation<Seq<MoneyErrors>, Money> restore(Currency currency, BigDecimal amount) {
    return Validation.combine(
            Option.of(amount).toValidation((MoneyErrors) new MoneyErrors.MissingAmount()),
            validateCurrency(currency))
        .ap(Money::new);
  }

  public Either<MoneyErrors, Money> add(Money other) {
    return ensureSameCurrency(this.currency, other.currency)
        .toEither()
        .map(matchingCurrency -> new Money(this.amount.add(other.amount), matchingCurrency));
  }

  public Either<MoneyErrors, Money> subtract(Money other) {
    return ensureSameCurrency(this.currency, other.currency)
        .toEither()
        .map(matchingCurrency -> new Money(this.amount.subtract(other.amount), matchingCurrency));
  }

  public Either<MoneyErrors, Money> convertTo(ExchangeRate exchangeRate) {
    if (!this.currency.equals(exchangeRate.baseCurrency())) {
      return Either.left(
          new MoneyErrors.CurrencyMismatch(
              exchangeRate.baseCurrency().toString(), this.currency.toString()));
    }
    BigDecimal convertedAmount =
        this.amount
            .multiply(exchangeRate.rate())
            .setScale(
                exchangeRate.targetCurrency().getDefaultFractionDigits(), RoundingMode.HALF_UP);
    return Either.right(new Money(convertedAmount, exchangeRate.targetCurrency()));
  }

  public Either<MoneyErrors, Integer> compareTo(Money other) {
    return ensureSameCurrency(this.currency, other.currency)
        .toEither()
        .map(ignored -> amount.compareTo(other.amount));
  }
}
