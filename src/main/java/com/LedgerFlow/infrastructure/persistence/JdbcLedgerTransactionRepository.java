package com.LedgerFlow.infrastructure.persistence;

import com.LedgerFlow.application.port.LedgerTransactionRepository;
import com.LedgerFlow.domain.account.AccountId;
import com.LedgerFlow.domain.ledger.EntryType;
import com.LedgerFlow.domain.ledger.LedgerEntry;
import com.LedgerFlow.domain.ledger.LedgerEntryId;
import com.LedgerFlow.domain.ledger.LedgerId;
import com.LedgerFlow.domain.ledger.LedgerStatus;
import com.LedgerFlow.domain.ledger.LedgerTransaction;
import com.LedgerFlow.domain.money.Money;
import com.LedgerFlow.util.Auditable;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcLedgerTransactionRepository implements LedgerTransactionRepository {
  private final JdbcTemplate jdbc;

  public JdbcLedgerTransactionRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Option<LedgerTransaction> findById(LedgerId id) {
    var headers =
        jdbc.query(
            """
            select id, reference, status, reversal_of, created_at, updated_at
            from ledger_transactions
            where id = ?
            """,
            this::mapHeader,
            id.value());
    if (headers.isEmpty()) {
      return Option.none();
    }
    List<LedgerEntry> entries =
        List.ofAll(
            jdbc.query(
                """
                select id, account_id, entry_type, currency, amount, description, created_at, updated_at
                from ledger_entries
                where ledger_transaction_id = ?
                order by created_at, id
                """,
                this::mapEntry,
                id.value()));
    Header header = headers.getFirst();
    return Option.some(
        new LedgerTransaction(
            header.id(),
            header.reference(),
            entries,
            header.status(),
            header.reversalOf(),
            header.audit()));
  }

  @Override
  public void save(LedgerTransaction transaction) {
    jdbc.update(
        """
        insert into ledger_transactions
          (id, reference, status, reversal_of, created_at, updated_at)
        values (?, ?, ?, ?, ?, ?)
        on conflict (id) do update set
          status = excluded.status,
          updated_at = excluded.updated_at
        """,
        transaction.id().value(),
        transaction.reference(),
        transaction.status().name(),
        transaction.reversalOf().map(LedgerId::value).getOrNull(),
        Timestamp.from(transaction.audit().createdAt()),
        transaction.audit().updatedAt().map(Timestamp::from).getOrNull());
    transaction
        .entries()
        .forEach(entry ->
            jdbc.update(
                """
                insert into ledger_entries
                  (id, ledger_transaction_id, account_id, entry_type, currency, amount, description, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (id) do nothing
                """,
                entry.id().value(),
                transaction.id().value(),
                entry.accountId().value(),
                entry.type().name(),
                entry.amount().getCurrency().getCurrencyCode(),
                entry.amount().getAmount(),
                entry.description().getOrNull(),
                Timestamp.from(entry.audit().createdAt()),
                entry.audit().updatedAt().map(Timestamp::from).getOrNull()));
  }

  private Header mapHeader(ResultSet row, int ignored) throws SQLException {
    return new Header(
        LedgerId.of(row.getObject("id", UUID.class)).get(),
        row.getString("reference"),
        LedgerStatus.valueOf(row.getString("status")),
        Option.of(row.getObject("reversal_of", UUID.class)).map(uuid -> LedgerId.of(uuid).get()),
        auditable(row));
  }

  private LedgerEntry mapEntry(ResultSet row, int ignored) throws SQLException {
    return new LedgerEntry(
        LedgerEntryId.of(row.getObject("id", UUID.class)).get(),
        AccountId.create(row.getObject("account_id", UUID.class)).get(),
        EntryType.valueOf(row.getString("entry_type")),
        Money.create(
                java.util.Currency.getInstance(row.getString("currency")),
                row.getBigDecimal("amount"))
            .get(),
        Option.of(row.getString("description")),
        auditable(row));
  }

  private static Auditable auditable(ResultSet row) throws SQLException {
    return new Auditable(
        row.getTimestamp("created_at").toInstant(),
        Option.of(row.getTimestamp("updated_at")).map(Timestamp::toInstant));
  }

  private record Header(
      LedgerId id,
      String reference,
      LedgerStatus status,
      Option<LedgerId> reversalOf,
      Auditable audit) {}
}
