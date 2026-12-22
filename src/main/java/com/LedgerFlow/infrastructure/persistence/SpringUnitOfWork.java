package com.LedgerFlow.infrastructure.persistence;

import com.LedgerFlow.application.port.UnitOfWork;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public final class SpringUnitOfWork implements UnitOfWork {
  private final TransactionTemplate transactions;

  public SpringUnitOfWork(PlatformTransactionManager transactionManager) {
    transactions = new TransactionTemplate(transactionManager);
  }

  @Override
  public <T> T execute(Supplier<T> work) {
    return transactions.execute(status -> work.get());
  }
}
