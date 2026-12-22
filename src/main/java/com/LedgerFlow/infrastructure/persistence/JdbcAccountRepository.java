package com.LedgerFlow.infrastructure.persistence;

import com.LedgerFlow.application.port.AccountRepository;
import com.LedgerFlow.domain.account.Account;
import com.LedgerFlow.domain.account.AccountId;
import com.LedgerFlow.domain.account.AccountStatus;
import com.LedgerFlow.domain.account.AccountType;
import com.LedgerFlow.domain.account.OverdraftPolicy;
import com.LedgerFlow.domain.money.Money;
import com.LedgerFlow.util.Auditable;
import io.vavr.control.Option;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAccountRepository implements AccountRepository {
  private static final String SELECT =
      """
      select id, name, account_type, currency, balance, status, overdraft_limit, created_at, updated_at
      from accounts
      where id = ?
      """;
  private final JdbcTemplate jdbc;

  public JdbcAccountRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Option<Account> findById(AccountId id) {
    return one(jdbc.query(SELECT, this::mapAccount, id.value()));
  }

  @Override
  public Option<Account> findByIdForUpdate(AccountId id) {
    return one(jdbc.query(SELECT + " for update", this::mapAccount, id.value()));
  }

  @Override
  public void save(Account account) {
    jdbc.update(
        """
        insert into accounts
          (id, name, account_type, currency, balance, status, overdraft_limit, created_at, updated_at)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?)
        on conflict (id) do update set
          name = excluded.name,
          account_type = excluded.account_type,
          currency = excluded.currency,
          balance = excluded.balance,
          status = excluded.status,
          overdraft_limit = excluded.overdraft_limit,
          updated_at = excluded.updated_at
        """,
        account.id().value(),
        account.name(),
        account.type().name(),
        account.currency().getCurrencyCode(),
        account.balance().getAmount(),
        account.status().name(),
        account.overdraftPolicy().limit(),
        Timestamp.from(account.audit().createdAt()),
        account.audit().updatedAt().map(Timestamp::from).getOrNull());
  }

  private Account mapAccount(ResultSet row, int rowNumber) throws SQLException {
    Currency currency = Currency.getInstance(row.getString("currency"));
    Money balance = Money.restore(currency, row.getBigDecimal("balance")).get();
    return new Account(
        AccountId.create(row.getObject("id", UUID.class)).get(),
        row.getString("name"),
        AccountType.valueOf(row.getString("account_type")),
        currency,
        balance,
        AccountStatus.valueOf(row.getString("status")),
        OverdraftPolicy.create(row.getBigDecimal("overdraft_limit")).get(),
        new Auditable(
            row.getTimestamp("created_at").toInstant(),
            Option.of(row.getTimestamp("updated_at")).map(Timestamp::toInstant)));
  }

  private static <T> Option<T> one(List<T> rows) {
    return rows.isEmpty() ? Option.none() : Option.some(rows.getFirst());
  }
}
