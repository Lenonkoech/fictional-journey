package com.LedgerFlow.application.service;

import com.LedgerFlow.application.command.ReverseTransferCommand;
import com.LedgerFlow.application.command.TransferMoneyCommand;
import com.LedgerFlow.application.error.ApplicationErrors;
import com.LedgerFlow.application.port.AccountRepository;
import com.LedgerFlow.application.port.IdempotencyCache;
import com.LedgerFlow.application.port.LedgerTransactionRepository;
import com.LedgerFlow.application.port.TransferEventPublisher;
import com.LedgerFlow.application.port.TransferRepository;
import com.LedgerFlow.application.port.UnitOfWork;
import com.LedgerFlow.application.usecase.TransferUseCases;
import com.LedgerFlow.domain.account.Account;
import com.LedgerFlow.domain.account.AccountId;
import com.LedgerFlow.domain.ledger.EntryType;
import com.LedgerFlow.domain.ledger.LedgerEntry;
import com.LedgerFlow.domain.ledger.LedgerErrors;
import com.LedgerFlow.domain.ledger.LedgerTransaction;
import com.LedgerFlow.domain.money.Money;
import com.LedgerFlow.domain.transfer.Transfer;
import com.LedgerFlow.domain.transfer.TransferId;
import com.LedgerFlow.domain.transfer.TransferStatus;
import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.time.Clock;
import java.util.UUID;

public final class TransferApplicationService implements TransferUseCases {
  private final AccountRepository accounts;
  private final TransferRepository transfers;
  private final LedgerTransactionRepository ledgers;
  private final UnitOfWork unitOfWork;
  private final IdempotencyCache idempotencyCache;
  private final TransferEventPublisher events;
  private final Clock clock;

  public TransferApplicationService(
      AccountRepository accounts,
      TransferRepository transfers,
      LedgerTransactionRepository ledgers,
      UnitOfWork unitOfWork,
      IdempotencyCache idempotencyCache,
      TransferEventPublisher events,
      Clock clock) {
    this.accounts = accounts;
    this.transfers = transfers;
    this.ledgers = ledgers;
    this.unitOfWork = unitOfWork;
    this.idempotencyCache = idempotencyCache;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public Either<ApplicationErrors, Transfer> transfer(TransferMoneyCommand command) {
    var idempotencyKey = Transfer.validateIdempotencyKey(command.idempotencyKey());
    if (idempotencyKey.isInvalid()) {
      return Either.left(new ApplicationErrors.InvalidTransfer(List.of(idempotencyKey.getError())));
    }
    var identifiers =
        validateIdentifiers(command.sourceAccountId(), command.destinationAccountId());
    if (identifiers.isLeft()) {
      return Either.left(identifiers.getLeft());
    }
    var money = Money.create(command.currency(), command.amount());
    if (money.isInvalid()) {
      return Either.left(new ApplicationErrors.InvalidMoney(money.getError()));
    }
    AccountId sourceId = identifiers.get()._1;
    AccountId destinationId = identifiers.get()._2;
    TransferMoneyCommand normalizedCommand =
        new TransferMoneyCommand(
            idempotencyKey.get(),
            command.sourceAccountId(),
            command.destinationAccountId(),
            command.currency(),
            command.amount());

    var result =
        unitOfWork.execute(
            () -> postTransfer(normalizedCommand, sourceId, destinationId, money.get()));
    if (result.isRight()) {
      idempotencyCache.remember(result.get().idempotencyKey(), result.get().id().value());
    }
    return result;
  }

  private Either<ApplicationErrors, Transfer> postTransfer(
      TransferMoneyCommand command, AccountId sourceId, AccountId destinationId, Money amount) {
    transfers.lockIdempotencyKey(command.idempotencyKey());
    Option<UUID> cached = idempotencyCache.findTransfer(command.idempotencyKey());
    if (cached.isDefined()) {
      Option<Transfer> cachedTransfer =
          TransferId.of(cached.get()).toOption().flatMap(transfers::findById);
      if (cachedTransfer.isDefined()) {
        return existingResult(
            cachedTransfer.get(), sourceId, destinationId, amount, command.idempotencyKey());
      }
    }
    Option<Transfer> existing = transfers.findByIdempotencyKey(command.idempotencyKey());
    if (existing.isDefined()) {
      return existingResult(
          existing.get(), sourceId, destinationId, amount, command.idempotencyKey());
    }

    var created = Transfer.create(command.idempotencyKey(), sourceId, destinationId, amount, clock);
    if (created.isInvalid()) {
      return Either.left(new ApplicationErrors.InvalidTransfer(created.getError()));
    }
    Transfer pending = created.get();

    Account source;
    Account destination;
    var locked = lockAccounts(sourceId, destinationId);
    if (locked.isLeft()) {
      return recordFailure(pending, locked.getLeft());
    }
    source = locked.get().first();
    destination = locked.get().second();

    var withdrawn = source.withdraw(amount, clock);
    if (withdrawn.isLeft()) {
      return recordFailure(
          pending, new ApplicationErrors.AccountOperationFailed(withdrawn.getLeft()));
    }
    var deposited = destination.deposit(amount, clock);
    if (deposited.isLeft()) {
      return recordFailure(
          pending, new ApplicationErrors.AccountOperationFailed(deposited.getLeft()));
    }

    var ledgerEntries =
        createEntries(withdrawn.get().id(), deposited.get().id(), amount, pending.id().toString());
    if (ledgerEntries.isLeft()) {
      return recordFailure(pending, new ApplicationErrors.InvalidLedger(ledgerEntries.getLeft()));
    }
    var ledgerCreated =
        LedgerTransaction.create(pending.id().toString(), ledgerEntries.get(), clock);
    if (ledgerCreated.isInvalid()) {
      return recordFailure(pending, new ApplicationErrors.InvalidLedger(ledgerCreated.getError()));
    }
    var postedLedger = ledgerCreated.get().post(clock);
    if (postedLedger.isLeft()) {
      return recordFailure(pending, new ApplicationErrors.InvalidLedger(postedLedger.getLeft()));
    }
    var postedTransfer = pending.post(postedLedger.get().id(), clock);
    if (postedTransfer.isLeft()) {
      return recordFailure(
          pending, new ApplicationErrors.InvalidTransfer(List.of(postedTransfer.getLeft())));
    }

    accounts.save(withdrawn.get());
    accounts.save(deposited.get());
    ledgers.save(postedLedger.get());
    transfers.save(postedTransfer.get());
    events.posted(postedTransfer.get());
    return Either.right(postedTransfer.get());
  }

  @Override
  public Either<ApplicationErrors, Transfer> reverse(ReverseTransferCommand command) {
    var transferId = TransferId.of(command.transferId());
    if (transferId.isInvalid()) {
      return Either.left(new ApplicationErrors.InvalidIdentifier(command.transferId()));
    }
    return unitOfWork.execute(() -> reverseTransfer(transferId.get()));
  }

  private Either<ApplicationErrors, Transfer> reverseTransfer(TransferId transferId) {
    Option<Transfer> existing = transfers.findByIdForUpdate(transferId);
    if (existing.isEmpty()) {
      return Either.left(new ApplicationErrors.TransferNotFound(transferId.value()));
    }
    Transfer transfer = existing.get();
    if (transfer.status() != TransferStatus.POSTED || transfer.ledgerTransactionId().isEmpty()) {
      return Either.left(
          new ApplicationErrors.TransferCannotBeReversed(
              "Transfer status is " + transfer.status()));
    }
    var locked = lockAccounts(transfer.sourceAccountId(), transfer.destinationAccountId());
    if (locked.isLeft()) {
      return Either.left(locked.getLeft());
    }
    var source = locked.get().first();
    var destination = locked.get().second();
    var restored = source.deposit(transfer.amount(), clock);
    if (restored.isLeft()) {
      return Either.left(new ApplicationErrors.AccountOperationFailed(restored.getLeft()));
    }
    var reclaimed = destination.withdraw(transfer.amount(), clock);
    if (reclaimed.isLeft()) {
      return Either.left(new ApplicationErrors.AccountOperationFailed(reclaimed.getLeft()));
    }
    Option<LedgerTransaction> ledger = ledgers.findById(transfer.ledgerTransactionId().get());
    if (ledger.isEmpty()) {
      return Either.left(
          new ApplicationErrors.LedgerNotFound(transfer.ledgerTransactionId().get().value()));
    }
    var reversal = ledger.get().reverse(clock);
    if (reversal.isLeft()) {
      return Either.left(new ApplicationErrors.InvalidLedger(reversal.getLeft()));
    }
    var reversedTransfer = transfer.reverse(clock);
    if (reversedTransfer.isLeft()) {
      return Either.left(
          new ApplicationErrors.InvalidTransfer(List.of(reversedTransfer.getLeft())));
    }
    accounts.save(restored.get());
    accounts.save(reclaimed.get());
    ledgers.save(reversal.get().original());
    ledgers.save(reversal.get().reversal());
    transfers.save(reversedTransfer.get());
    events.reversed(reversedTransfer.get());
    return Either.right(reversedTransfer.get());
  }

  @Override
  public Option<Transfer> find(TransferId id) {
    return transfers.findById(id);
  }

  private Either<ApplicationErrors, Transfer> existingResult(
      Transfer existing, AccountId source, AccountId destination, Money amount, String key) {
    if (!existing.matches(source, destination, amount, key)) {
      return Either.left(new ApplicationErrors.IdempotencyConflict(key));
    }
    if (existing.status() == TransferStatus.FAILED) {
      return Either.left(new ApplicationErrors.TransferAlreadyProcessed(key));
    }
    return Either.right(existing);
  }

  private Either<ApplicationErrors, AccountPair> lockAccounts(
      AccountId sourceId, AccountId destinationId) {
    boolean sourceFirst = sourceId.value().compareTo(destinationId.value()) <= 0;
    AccountId firstId = sourceFirst ? sourceId : destinationId;
    AccountId secondId = sourceFirst ? destinationId : sourceId;
    Option<Account> first = accounts.findByIdForUpdate(firstId);
    if (first.isEmpty()) {
      return Either.left(new ApplicationErrors.AccountNotFound(firstId.value()));
    }
    Option<Account> second = accounts.findByIdForUpdate(secondId);
    if (second.isEmpty()) {
      return Either.left(new ApplicationErrors.AccountNotFound(secondId.value()));
    }
    return Either.right(
        new AccountPair(
            sourceFirst ? first.get() : second.get(), sourceFirst ? second.get() : first.get()));
  }

  private Either<LedgerErrors, List<LedgerEntry>> createEntries(
      AccountId sourceId, AccountId destinationId, Money amount, String reference) {
    var sourceEntry =
        LedgerEntry.create(sourceId, EntryType.CREDIT, amount, "Transfer " + reference, clock);
    if (sourceEntry.isInvalid()) {
      return Either.left(sourceEntry.getError().head());
    }
    var destinationEntry =
        LedgerEntry.create(destinationId, EntryType.DEBIT, amount, "Transfer " + reference, clock);
    if (destinationEntry.isInvalid()) {
      return Either.left(destinationEntry.getError().head());
    }
    return Either.right(List.of(sourceEntry.get(), destinationEntry.get()));
  }

  private Either<ApplicationErrors, Transfer> recordFailure(
      Transfer pending, ApplicationErrors error) {
    pending.fail(error.toString(), clock).toOption().peek(transfers::save);
    return Either.left(error);
  }

  private static Either<ApplicationErrors, Identifiers> validateIdentifiers(
      UUID source, UUID destination) {
    var sourceId = AccountId.create(source);
    if (sourceId.isInvalid()) {
      return Either.left(new ApplicationErrors.InvalidIdentifier(source));
    }
    var destinationId = AccountId.create(destination);
    if (destinationId.isInvalid()) {
      return Either.left(new ApplicationErrors.InvalidIdentifier(destination));
    }
    return Either.right(new Identifiers(sourceId.get(), destinationId.get()));
  }

  private record Identifiers(AccountId _1, AccountId _2) {}

  private record AccountPair(Account first, Account second) {}
}
