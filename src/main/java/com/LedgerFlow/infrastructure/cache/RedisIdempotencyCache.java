package com.LedgerFlow.infrastructure.cache;

import com.LedgerFlow.application.port.IdempotencyCache;
import io.vavr.control.Option;
import io.vavr.control.Try;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "ledgerflow.redis.enabled", havingValue = "true")
public final class RedisIdempotencyCache implements IdempotencyCache {
  private static final Duration TTL = Duration.ofHours(24);
  private static final Logger LOGGER = LoggerFactory.getLogger(RedisIdempotencyCache.class);
  private final StringRedisTemplate redis;

  public RedisIdempotencyCache(StringRedisTemplate redis) {
    this.redis = redis;
  }

  @Override
  public Option<UUID> findTransfer(String idempotencyKey) {
    return Try.of(() -> redis.opsForValue().get(key(idempotencyKey)))
        .map(Option::of)
        .map(value -> value.map(UUID::fromString))
        .onFailure(error -> LOGGER.warn("Redis idempotency lookup failed; using PostgreSQL", error))
        .getOrElse(Option.none());
  }

  @Override
  public void remember(String idempotencyKey, UUID transferId) {
    Try.run(() -> redis.opsForValue().set(key(idempotencyKey), transferId.toString(), TTL))
        .onFailure(error ->
            LOGGER.warn("Redis idempotency write failed; PostgreSQL remains authoritative", error));
  }

  private static String key(String idempotencyKey) {
    return "ledgerflow:transfer:" + idempotencyKey;
  }
}
