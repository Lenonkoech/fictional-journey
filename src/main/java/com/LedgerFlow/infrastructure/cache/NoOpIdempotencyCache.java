package com.LedgerFlow.infrastructure.cache;

import com.LedgerFlow.application.port.IdempotencyCache;
import io.vavr.control.Option;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
    name = "ledgerflow.redis.enabled",
    havingValue = "false",
    matchIfMissing = true)
public final class NoOpIdempotencyCache implements IdempotencyCache {
  @Override
  public Option<UUID> findTransfer(String idempotencyKey) {
    return Option.none();
  }

  @Override
  public void remember(String idempotencyKey, UUID transferId) {}
}
