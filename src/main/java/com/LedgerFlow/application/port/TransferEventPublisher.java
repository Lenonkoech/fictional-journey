package com.LedgerFlow.application.port;

import com.LedgerFlow.domain.transfer.Transfer;

public interface TransferEventPublisher {
  void posted(Transfer transfer);

  void reversed(Transfer transfer);
}
