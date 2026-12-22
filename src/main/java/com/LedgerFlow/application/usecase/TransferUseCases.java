package com.LedgerFlow.application.usecase;

import com.LedgerFlow.application.command.ReverseTransferCommand;
import com.LedgerFlow.application.command.TransferMoneyCommand;
import com.LedgerFlow.application.error.ApplicationErrors;
import com.LedgerFlow.domain.transfer.Transfer;
import com.LedgerFlow.domain.transfer.TransferId;
import io.vavr.control.Either;
import io.vavr.control.Option;

public interface TransferUseCases {
  Either<ApplicationErrors, Transfer> transfer(TransferMoneyCommand command);

  Either<ApplicationErrors, Transfer> reverse(ReverseTransferCommand command);

  Option<Transfer> find(TransferId id);
}
