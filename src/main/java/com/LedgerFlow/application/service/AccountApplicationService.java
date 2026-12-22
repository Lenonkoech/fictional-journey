package com.LedgerFlow.application.service;

import com.LedgerFlow.application.command.AccountMoneyCommand;
import com.LedgerFlow.application.command.CreateAccountCommand;
import com.LedgerFlow.application.error.ApplicationErrors;
import com.LedgerFlow.application.port.AccountRepository;
import com.LedgerFlow.application.port.UnitOfWork;
import com.LedgerFlow.application.usecase.AccountUseCases;
import com.LedgerFlow.domain.account.Account;
import com.LedgerFlow.domain.account.AccountId;
import com.LedgerFlow.domain.account.AccountType;
import com.LedgerFlow.domain.account.OverdraftPolicy;
import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.time.Clock;

public final class AccountApplicationService implements AccountUseCases {
  private final AccountRepository accounts;
  private final UnitOfWork unitOfWork;
  private final Clock clock;

  public AccountApplicationService(AccountRepository accounts, UnitOfWork unitOfWork, Clock clock) {
    this.accounts = accounts;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
  }

  @Override
  public Either<ApplicationErrors, Account> create(CreateAccountCommand command) {
    OverdraftPolicy policy;
    if (command.overdraftLimit() == null) {
      policy = OverdraftPolicy.none();
    } else {
      var createdPolicy = OverdraftPolicy.create(command.overdraftLimit());
      if (createdPolicy.isInvalid()) {
        return Either.left(new ApplicationErrors.InvalidAccount(List.of(createdPolicy.getError())));
      }
      policy = createdPolicy.get();
    }
    return Account.create(
            command.name(),
            command.type() == null ? AccountType.CHECKING : command.type(),
            command.currency(),
            policy,
            clock)
        .toEither()
        .mapLeft(error -> (ApplicationErrors) new ApplicationErrors.InvalidAccount(error))
        .peek(accounts::save);
  }

  @Override
  public Option<Account> find(AccountId id) {
    return accounts.findById(id);
  }

  @Override
  public Either<ApplicationErrors, Account> deposit(AccountMoneyCommand command) {
    return changeBalance(command, true);
  }

  @Override
  public Either<ApplicationErrors, Account> withdraw(AccountMoneyCommand command) {
    return changeBalance(command, false);
  }

  private Either<ApplicationErrors, Account> changeBalance(
      AccountMoneyCommand command, boolean deposit) {
    var accountId = AccountId.create(command.accountId());
    if (accountId.isInvalid()) {
      return Either.left(new ApplicationErrors.InvalidIdentifier(command.accountId()));
    }
    return unitOfWork.execute(() -> {
      var locked = accounts.findByIdForUpdate(accountId.get());
      if (locked.isEmpty()) {
        return Either.left(new ApplicationErrors.AccountNotFound(command.accountId()));
      }
      var amount =
          com.LedgerFlow.domain.money.Money.create(locked.get().currency(), command.amount());
      if (amount.isInvalid()) {
        return Either.left(new ApplicationErrors.InvalidMoney(amount.getError()));
      }
      var changed =
          deposit
              ? locked.get().deposit(amount.get(), clock)
              : locked.get().withdraw(amount.get(), clock);
      return changed
          .mapLeft(error -> (ApplicationErrors) new ApplicationErrors.AccountOperationFailed(error))
          .peek(accounts::save);
    });
  }
}
