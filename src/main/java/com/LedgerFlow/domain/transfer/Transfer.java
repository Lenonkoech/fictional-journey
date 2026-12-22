package com.LedgerFlow.domain.transfer;

import com.LedgerFlow.domain.account.AccountId;
import com.LedgerFlow.domain.ledger.LedgerId;
import com.LedgerFlow.domain.money.Money;
import com.LedgerFlow.util.Auditable;
import io.vavr.collection.List;
import io.vavr.collection.Seq;
import io.vavr.control.Either;
import io.vavr.control.Option;
import io.vavr.control.Validation;
import java.time.Clock;

public record Transfer(
    TransferId id,
    String idempotencyKey,
    AccountId sourceAccountId,
    AccountId destinationAccountId,
    Money amount,
    TransferStatus status,
    Option<LedgerId> ledgerTransactionId,
    Option<String> failureReason,
    Auditable audit) {
  private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

  public static Validation<Seq<TransferErrors>, Transfer> create(
      String idempotencyKey,
      AccountId sourceAccountId,
      AccountId destinationAccountId,
      Money amount,
      Clock clock) {
    return Validation.combine(
            validateIdempotencyKey(idempotencyKey),
            validateAccount(sourceAccountId),
            validateAccount(destinationAccountId),
            validateAmount(amount),
            validateClock(clock))
        .ap((validKey, source, destination, validAmount, validClock) ->
            new Transfer(
                TransferId.generate(),
                validKey,
                source,
                destination,
                validAmount,
                TransferStatus.PENDING,
                Option.none(),
                Option.none(),
                Auditable.createdNow(validClock)))
        .flatMap(transfer ->
            transfer.sourceAccountId().equals(transfer.destinationAccountId())
                ? Validation.invalid(List.of(new TransferErrors.SameAccount()))
                : Validation.valid(transfer));
  }

  public Either<TransferErrors, Transfer> post(LedgerId ledgerId, Clock clock) {
    if (status != TransferStatus.PENDING) {
      return Either.left(new TransferErrors.InvalidTransition(status, TransferStatus.POSTED));
    }
    if (ledgerId == null || clock == null) {
      return Either.left(
          clock == null
              ? new TransferErrors.MissingClock()
              : new TransferErrors.MissingLedgerTransactionId());
    }
    return Either.right(
        new Transfer(
            id,
            idempotencyKey,
            sourceAccountId,
            destinationAccountId,
            amount,
            TransferStatus.POSTED,
            Option.some(ledgerId),
            Option.none(),
            audit.touched(clock)));
  }

  public Either<TransferErrors, Transfer> fail(String reason, Clock clock) {
    if (status != TransferStatus.PENDING) {
      return Either.left(new TransferErrors.InvalidTransition(status, TransferStatus.FAILED));
    }
    if (clock == null) {
      return Either.left(new TransferErrors.MissingClock());
    }
    return Either.right(
        new Transfer(
            id,
            idempotencyKey,
            sourceAccountId,
            destinationAccountId,
            amount,
            TransferStatus.FAILED,
            ledgerTransactionId,
            Option.of(reason).filter(value -> !value.isBlank()),
            audit.touched(clock)));
  }

  public Either<TransferErrors, Transfer> reverse(Clock clock) {
    if (status != TransferStatus.POSTED) {
      return Either.left(new TransferErrors.InvalidTransition(status, TransferStatus.REVERSED));
    }
    if (clock == null) {
      return Either.left(new TransferErrors.MissingClock());
    }
    return Either.right(
        new Transfer(
            id,
            idempotencyKey,
            sourceAccountId,
            destinationAccountId,
            amount,
            TransferStatus.REVERSED,
            ledgerTransactionId,
            Option.none(),
            audit.touched(clock)));
  }

  public boolean matches(
      AccountId source, AccountId destination, Money requestedAmount, String requestedKey) {
    return source.equals(sourceAccountId)
        && destination.equals(destinationAccountId)
        && requestedAmount.getCurrency().equals(amount.getCurrency())
        && requestedAmount.getAmount().compareTo(amount.getAmount()) == 0
        && idempotencyKey.equals(requestedKey);
  }

  public static Validation<TransferErrors, String> validateIdempotencyKey(String key) {
    if (key == null || key.isBlank()) {
      return Validation.invalid(new TransferErrors.MissingIdempotencyKey());
    }
    String trimmed = key.strip();
    return trimmed.length() > MAX_IDEMPOTENCY_KEY_LENGTH
        ? Validation.invalid(new TransferErrors.IdempotencyKeyTooLong(MAX_IDEMPOTENCY_KEY_LENGTH))
        : Validation.valid(trimmed);
  }

  private static Validation<TransferErrors, AccountId> validateAccount(AccountId accountId) {
    return accountId == null
        ? Validation.invalid(new TransferErrors.MissingAccountId())
        : Validation.valid(accountId);
  }

  private static Validation<TransferErrors, Money> validateAmount(Money amount) {
    if (amount == null) {
      return Validation.invalid(new TransferErrors.MissingAmount());
    }
    return amount.isPositive()
        ? Validation.valid(amount)
        : Validation.invalid(new TransferErrors.AmountMustBePositive(amount.getAmount()));
  }

  private static Validation<TransferErrors, Clock> validateClock(Clock clock) {
    return clock == null
        ? Validation.invalid(new TransferErrors.MissingClock())
        : Validation.valid(clock);
  }
}
