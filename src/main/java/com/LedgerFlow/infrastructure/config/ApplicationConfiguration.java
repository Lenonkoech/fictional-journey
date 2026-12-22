package com.LedgerFlow.infrastructure.config;

import com.LedgerFlow.application.port.AccountRepository;
import com.LedgerFlow.application.port.IdempotencyCache;
import com.LedgerFlow.application.port.LedgerTransactionRepository;
import com.LedgerFlow.application.port.TransferEventPublisher;
import com.LedgerFlow.application.port.TransferRepository;
import com.LedgerFlow.application.port.UnitOfWork;
import com.LedgerFlow.application.service.AccountApplicationService;
import com.LedgerFlow.application.service.TransferApplicationService;
import com.LedgerFlow.application.usecase.AccountUseCases;
import com.LedgerFlow.application.usecase.TransferUseCases;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class ApplicationConfiguration {
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  AccountUseCases accountUseCases(AccountRepository accounts, UnitOfWork unitOfWork, Clock clock) {
    return new AccountApplicationService(accounts, unitOfWork, clock);
  }

  @Bean
  TransferUseCases transferUseCases(
      AccountRepository accounts,
      TransferRepository transfers,
      LedgerTransactionRepository ledgers,
      UnitOfWork unitOfWork,
      IdempotencyCache idempotencyCache,
      TransferEventPublisher events,
      Clock clock) {
    return new TransferApplicationService(
        accounts, transfers, ledgers, unitOfWork, idempotencyCache, events, clock);
  }
}
