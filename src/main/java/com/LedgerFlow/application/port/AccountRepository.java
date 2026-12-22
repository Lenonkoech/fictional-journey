package com.LedgerFlow.application.port;

import com.LedgerFlow.domain.account.Account;
import com.LedgerFlow.domain.account.AccountId;
import io.vavr.control.Option;

public interface AccountRepository {
  Option<Account> findById(AccountId id);

  Option<Account> findByIdForUpdate(AccountId id);

  void save(Account account);
}
