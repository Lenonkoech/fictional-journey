package com.LedgerFlow.application.usecase;

import com.LedgerFlow.application.command.AccountMoneyCommand;
import com.LedgerFlow.application.command.CreateAccountCommand;
import com.LedgerFlow.application.error.ApplicationErrors;
import com.LedgerFlow.domain.account.Account;
import com.LedgerFlow.domain.account.AccountId;
import io.vavr.control.Either;
import io.vavr.control.Option;

public interface AccountUseCases {
  Either<ApplicationErrors, Account> create(CreateAccountCommand command);

  Either<ApplicationErrors, Account> deposit(AccountMoneyCommand command);

  Either<ApplicationErrors, Account> withdraw(AccountMoneyCommand command);

  Option<Account> find(AccountId id);
}
