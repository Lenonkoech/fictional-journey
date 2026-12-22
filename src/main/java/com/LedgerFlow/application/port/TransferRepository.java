package com.LedgerFlow.application.port;

import com.LedgerFlow.domain.transfer.Transfer;
import com.LedgerFlow.domain.transfer.TransferId;
import io.vavr.control.Option;

public interface TransferRepository {
  void lockIdempotencyKey(String idempotencyKey);

  Option<Transfer> findById(TransferId id);

  Option<Transfer> findByIdForUpdate(TransferId id);

  Option<Transfer> findByIdempotencyKey(String idempotencyKey);

  void save(Transfer transfer);
}
