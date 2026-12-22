package com.LedgerFlow.infrastructure.messaging;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "ledgerflow.rabbit.enabled", havingValue = "true")
public class RabbitOutboxDispatcher {
  private final JdbcTemplate jdbc;
  private final RabbitTemplate rabbit;

  public RabbitOutboxDispatcher(JdbcTemplate jdbc, RabbitTemplate rabbit) {
    this.jdbc = jdbc;
    this.rabbit = rabbit;
  }

  @Scheduled(fixedDelayString = "${ledgerflow.rabbit.poll-ms:1000}")
  @Transactional
  public void publishPending() {
    var events =
        jdbc.query(
            """
            select id, event_type, payload::text
            from outbox_events
            where published_at is null
            order by created_at
            limit 100
            for update skip locked
            """,
            (row, ignored) ->
                new Pending(
                    row.getObject("id", UUID.class),
                    row.getString("event_type"),
                    row.getString("payload")));
    for (Pending event : events) {
      rabbit.convertAndSend("ledgerflow.events", event.eventType(), event.payload());
      jdbc.update(
          "update outbox_events set published_at = ? where id = ?",
          Timestamp.from(Instant.now()),
          event.id());
    }
  }

  private record Pending(UUID id, String eventType, String payload) {}
}
