package com.LedgerFlow.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.LedgerFlow.application.command.ReverseTransferCommand;
import com.LedgerFlow.application.command.TransferMoneyCommand;
import com.LedgerFlow.application.error.ApplicationErrors;
import com.LedgerFlow.application.port.AccountRepository;
import com.LedgerFlow.application.port.IdempotencyCache;
import com.LedgerFlow.application.port.LedgerTransactionRepository;
import com.LedgerFlow.application.port.TransferEventPublisher;
import com.LedgerFlow.application.port.TransferRepository;
import com.LedgerFlow.application.port.UnitOfWork;
import com.LedgerFlow.application.service.TransferApplicationService;
import com.LedgerFlow.domain.account.Account;
import com.LedgerFlow.domain.account.AccountId;
import com.LedgerFlow.domain.ledger.EntryType;
import com.LedgerFlow.domain.ledger.LedgerId;
import com.LedgerFlow.domain.ledger.LedgerTransaction;
import com.LedgerFlow.domain.money.Money;
import com.LedgerFlow.domain.transfer.Transfer;
import com.LedgerFlow.domain.transfer.TransferId;
import com.LedgerFlow.domain.transfer.TransferStatus;
import io.vavr.control.Option;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransferApplicationServiceTest {
  private static final Currency KES = Currency.getInstance("KES");
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
  private InMemoryAccounts accounts;
  private InMemoryTransfers transfers;
  private InMemoryLedgers ledgers;
  private RecordingEvents events;
  private TransferApplicationService service;

  @BeforeEach
  void setUp() {
    accounts = new InMemoryAccounts();
    transfers = new InMemoryTransfers();
    ledgers = new InMemoryLedgers();
    events = new RecordingEvents();
    service =
        new TransferApplicationService(
            accounts,
            transfers,
            ledgers,
            new ImmediateUnitOfWork(),
            new InMemoryCache(),
            events,
            CLOCK);
  }

  @Test
  void postsMoneyAndOneBalancedLedgerExactlyOnceForAnIdempotencyKey() {
    Account source = account("Source", "100");
    Account destination = account("Destination", "10");
    accounts.save(source);
    accounts.save(destination);
    var command = command("transfer-1", source.id(), destination.id(), new BigDecimal("25"));

    var first = service.transfer(command);
    var second =
        service.transfer(
            command(" transfer-1 ", source.id(), destination.id(), new BigDecimal("25")));

    assertThat(first.isRight()).isTrue();
    assertThat(second.get().id()).isEqualTo(first.get().id());
    assertThat(accounts.findById(source.id()).get().balance().getAmount())
        .isEqualByComparingTo("75");
    assertThat(accounts.findById(destination.id()).get().balance().getAmount())
        .isEqualByComparingTo("35");
    LedgerTransaction ledger = ledgers.findById(first.get().ledgerTransactionId().get()).get();
    assertThat(ledger.entries().map(entry -> entry.type()))
        .containsExactly(EntryType.CREDIT, EntryType.DEBIT);
    assertThat(events.posted).isEqualTo(1);
    assertThat(transfers.values.size()).isEqualTo(1);
  }

  @Test
  void rejectsTheSameKeyWhenTheFinancialRequestChanges() {
    Account source = account("Source", "100");
    Account destination = account("Destination", "0");
    accounts.save(source);
    accounts.save(destination);
    service.transfer(command("stable-key", source.id(), destination.id(), BigDecimal.TEN));

    var conflict =
        service.transfer(
            command("stable-key", source.id(), destination.id(), new BigDecimal("11")));

    assertThat(conflict.getLeft()).isInstanceOf(ApplicationErrors.IdempotencyConflict.class);
  }

  @Test
  void recordsAFailedLifecycleWhenFundsAreInsufficient() {
    Account source = account("Source", "5");
    Account destination = account("Destination", "0");
    accounts.save(source);
    accounts.save(destination);
    var command = command("failed-transfer", source.id(), destination.id(), BigDecimal.TEN);

    var failed = service.transfer(command);
    var repeated = service.transfer(command);

    assertThat(failed.getLeft()).isInstanceOf(ApplicationErrors.AccountOperationFailed.class);
    assertThat(repeated.getLeft()).isInstanceOf(ApplicationErrors.TransferAlreadyProcessed.class);
    assertThat(transfers.values.values().iterator().next().status())
        .isEqualTo(TransferStatus.FAILED);
    assertThat(accounts.findById(source.id()).get().balance().getAmount())
        .isEqualByComparingTo("5");
  }

  @Test
  void reversesAccountsAndLedgerAsOneUseCase() {
    Account source = account("Source", "100");
    Account destination = account("Destination", "25");
    accounts.save(source);
    accounts.save(destination);
    Transfer posted =
        service
            .transfer(command("reversible", source.id(), destination.id(), BigDecimal.TEN))
            .get();

    Transfer reversed = service.reverse(new ReverseTransferCommand(posted.id().value())).get();

    assertThat(reversed.status()).isEqualTo(TransferStatus.REVERSED);
    assertThat(accounts.findById(source.id()).get().balance().getAmount())
        .isEqualByComparingTo("100");
    assertThat(accounts.findById(destination.id()).get().balance().getAmount())
        .isEqualByComparingTo("25");
    assertThat(ledgers.values).hasSize(2);
    assertThat(events.reversed).isEqualTo(1);
  }

  @Test
  void rejectsASecondReversalAfterTheTransferWasReversed() {
    Account source = account("Source", "100");
    Account destination = account("Destination", "0");
    accounts.save(source);
    accounts.save(destination);
    Transfer posted =
        service
            .transfer(command("single-reversal", source.id(), destination.id(), BigDecimal.TEN))
            .get();

    service.reverse(new ReverseTransferCommand(posted.id().value()));
    var duplicate = service.reverse(new ReverseTransferCommand(posted.id().value()));

    assertThat(duplicate.getLeft()).isInstanceOf(ApplicationErrors.TransferCannotBeReversed.class);
    assertThat(accounts.findById(source.id()).get().balance().getAmount())
        .isEqualByComparingTo("100");
    assertThat(events.reversed).isEqualTo(1);
  }

  private TransferMoneyCommand command(
      String key, AccountId source, AccountId destination, BigDecimal amount) {
    return new TransferMoneyCommand(key, source.value(), destination.value(), KES, amount);
  }

  private Account account(String name, String balance) {
    Account account = Account.create(name, KES, CLOCK).get();
    BigDecimal amount = new BigDecimal(balance);
    return amount.signum() == 0
        ? account
        : account.deposit(Money.create(KES, amount).get(), CLOCK).get();
  }

  private static final class InMemoryAccounts implements AccountRepository {
    private final Map<UUID, Account> values = new HashMap<>();

    @Override
    public Option<Account> findById(AccountId id) {
      return Option.of(values.get(id.value()));
    }

    @Override
    public Option<Account> findByIdForUpdate(AccountId id) {
      return findById(id);
    }

    @Override
    public void save(Account account) {
      values.put(account.id().value(), account);
    }
  }

  private static final class InMemoryTransfers implements TransferRepository {
    private final Map<UUID, Transfer> values = new HashMap<>();

    @Override
    public void lockIdempotencyKey(String idempotencyKey) {}

    @Override
    public Option<Transfer> findById(TransferId id) {
      return Option.of(values.get(id.value()));
    }

    @Override
    public Option<Transfer> findByIdForUpdate(TransferId id) {
      return findById(id);
    }

    @Override
    public Option<Transfer> findByIdempotencyKey(String idempotencyKey) {
      return Option.ofOptional(
          values.values().stream()
              .filter(transfer -> transfer.idempotencyKey().equals(idempotencyKey))
              .findFirst());
    }

    @Override
    public void save(Transfer transfer) {
      values.put(transfer.id().value(), transfer);
    }
  }

  private static final class InMemoryLedgers implements LedgerTransactionRepository {
    private final Map<UUID, LedgerTransaction> values = new HashMap<>();

    @Override
    public Option<LedgerTransaction> findById(LedgerId id) {
      return Option.of(values.get(id.value()));
    }

    @Override
    public void save(LedgerTransaction transaction) {
      values.put(transaction.id().value(), transaction);
    }
  }

  private static final class ImmediateUnitOfWork implements UnitOfWork {
    @Override
    public <T> T execute(Supplier<T> work) {
      return work.get();
    }
  }

  private static final class InMemoryCache implements IdempotencyCache {
    private final Map<String, UUID> values = new HashMap<>();

    @Override
    public Option<UUID> findTransfer(String idempotencyKey) {
      return Option.of(values.get(idempotencyKey));
    }

    @Override
    public void remember(String idempotencyKey, UUID transferId) {
      values.put(idempotencyKey, transferId);
    }
  }

  private static final class RecordingEvents implements TransferEventPublisher {
    private int posted;
    private int reversed;

    @Override
    public void posted(Transfer transfer) {
      posted++;
    }

    @Override
    public void reversed(Transfer transfer) {
      reversed++;
    }
  }
}
