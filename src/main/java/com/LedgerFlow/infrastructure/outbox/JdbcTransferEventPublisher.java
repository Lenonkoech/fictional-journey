package com.LedgerFlow.infrastructure.outbox;

import com.LedgerFlow.application.port.TransferEventPublisher;
import com.LedgerFlow.domain.transfer.Transfer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public final class JdbcTransferEventPublisher implements TransferEventPublisher {
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public JdbcTransferEventPublisher(JdbcTemplate jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  @Override
  public void posted(Transfer transfer) {
    persist("transfer.posted", transfer);
  }

  @Override
  public void reversed(Transfer transfer) {
    persist("transfer.reversed", transfer);
  }

  private void persist(String eventType, Transfer transfer) {
    String payload;
    try {
      payload =
          json.writeValueAsString(
              Map.of(
                  "transferId",
                  transfer.id().value(),
                  "status",
                  transfer.status().name(),
                  "sourceAccountId",
                  transfer.sourceAccountId().value(),
                  "destinationAccountId",
                  transfer.destinationAccountId().value(),
                  "currency",
                  transfer.amount().getCurrency().getCurrencyCode(),
                  "amount",
                  transfer.amount().getAmount()));
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Unable to serialize transfer event", exception);
    }
    jdbc.update(
        """
        insert into outbox_events (id, event_type, aggregate_id, payload, created_at)
        values (?, ?, ?, cast(? as jsonb), ?)
        """,
        UUID.randomUUID(),
        eventType,
        transfer.id().value(),
        payload,
        Timestamp.from(Instant.now()));
  }
}
