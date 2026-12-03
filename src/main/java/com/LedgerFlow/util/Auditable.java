package com.LedgerFlow.util;

import io.vavr.control.Option;
import java.time.Clock;
import java.time.Instant;

public record Auditable(Instant createdAt, Option<Instant> updatedAt) {
  public static Auditable createdNow(Clock clock) {
    return new Auditable(clock.instant(), Option.none());
  }

  public Auditable touched(Clock clock) {
    return new Auditable(createdAt, Option.some(clock.instant()));
  }
}
