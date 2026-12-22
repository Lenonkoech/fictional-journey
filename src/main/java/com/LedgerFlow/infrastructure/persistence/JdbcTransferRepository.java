package com.LedgerFlow.infrastructure.persistence;

import com.LedgerFlow.application.port.TransferRepository;
import com.LedgerFlow.domain.account.AccountId;
import com.LedgerFlow.domain.ledger.LedgerId;
import com.LedgerFlow.domain.money.Money;
import com.LedgerFlow.domain.transfer.Transfer;
import com.LedgerFlow.domain.transfer.TransferId;
import com.LedgerFlow.domain.transfer.TransferStatus;
import com.LedgerFlow.util.Auditable;
import io.vavr.control.Option;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Currency;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcTransferRepository implements TransferRepository {
  private static final String COLUMNS =
      """
      select id, idempotency_key, source_account_id, destination_account_id, currency, amount,
             status, ledger_transaction_id, failure_reason, created_at, updated_at
      from transfers
      """;
  private final JdbcTemplate jdbc;

  public JdbcTransferRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void lockIdempotencyKey(String idempotencyKey) {
    jdbc.queryForObject("select pg_advisory_xact_lock(hashtext(?))", Object.class, idempotencyKey);
  }

  @Override
  public Option<Transfer> findById(TransferId id) {
    return one(COLUMNS + " where id = ?", id.value());
  }

  @Override
  public Option<Transfer> findByIdForUpdate(TransferId id) {
    return one(COLUMNS + " where id = ? for update", id.value());
  }

  @Override
  public Option<Transfer> findByIdempotencyKey(String idempotencyKey) {
    return one(COLUMNS + " where idempotency_key = ?", idempotencyKey);
  }

  @Override
  public void save(Transfer transfer) {
    jdbc.update(
        """
        insert into transfers
          (id, idempotency_key, source_account_id, destination_account_id, currency, amount,
           status, ledger_transaction_id, failure_reason, created_at, updated_at)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        on conflict (id) do update set
          status = excluded.status,
          ledger_transaction_id = excluded.ledger_transaction_id,
          failure_reason = excluded.failure_reason,
          updated_at = excluded.updated_at
        """,
        transfer.id().value(),
        transfer.idempotencyKey(),
        transfer.sourceAccountId().value(),
        transfer.destinationAccountId().value(),
        transfer.amount().getCurrency().getCurrencyCode(),
        transfer.amount().getAmount(),
        transfer.status().name(),
        transfer.ledgerTransactionId().map(LedgerId::value).getOrNull(),
        transfer.failureReason().getOrNull(),
        Timestamp.from(transfer.audit().createdAt()),
        transfer.audit().updatedAt().map(Timestamp::from).getOrNull());
  }

  private Option<Transfer> one(String sql, Object argument) {
    var rows = jdbc.query(sql, this::mapTransfer, argument);
    return rows.isEmpty() ? Option.none() : Option.some(rows.getFirst());
  }

  private Transfer mapTransfer(ResultSet row, int ignored) throws SQLException {
    return new Transfer(
        TransferId.of(row.getObject("id", UUID.class)).get(),
        row.getString("idempotency_key"),
        AccountId.create(row.getObject("source_account_id", UUID.class)).get(),
        AccountId.create(row.getObject("destination_account_id", UUID.class)).get(),
        Money.create(Currency.getInstance(row.getString("currency")), row.getBigDecimal("amount"))
            .get(),
        TransferStatus.valueOf(row.getString("status")),
        Option.of(row.getObject("ledger_transaction_id", UUID.class))
            .map(uuid -> LedgerId.of(uuid).get()),
        Option.of(row.getString("failure_reason")),
        new Auditable(
            row.getTimestamp("created_at").toInstant(),
            Option.of(row.getTimestamp("updated_at")).map(Timestamp::toInstant)));
  }
}
