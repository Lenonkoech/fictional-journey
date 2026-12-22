package com.LedgerFlow.application.port;

import io.vavr.control.Option;
import java.util.UUID;

public interface IdempotencyCache {
  Option<UUID> findTransfer(String idempotencyKey);

  void remember(String idempotencyKey, UUID transferId);
}
