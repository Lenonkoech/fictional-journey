package com.LedgerFlow.application.port;

import com.LedgerFlow.domain.ledger.LedgerId;
import com.LedgerFlow.domain.ledger.LedgerTransaction;
import io.vavr.control.Option;

public interface LedgerTransactionRepository {
  Option<LedgerTransaction> findById(LedgerId id);

  void save(LedgerTransaction transaction);
}
