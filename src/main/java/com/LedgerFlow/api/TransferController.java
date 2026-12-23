package com.LedgerFlow.api;

import com.LedgerFlow.api.dto.TransferRequest;
import com.LedgerFlow.api.dto.TransferResponse;
import com.LedgerFlow.application.command.ReverseTransferCommand;
import com.LedgerFlow.application.command.TransferMoneyCommand;
import com.LedgerFlow.application.usecase.TransferUseCases;
import com.LedgerFlow.domain.transfer.TransferId;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {
  private final TransferUseCases transfers;

  public TransferController(TransferUseCases transfers) {
    this.transfers = transfers;
  }

  @PostMapping
  public ResponseEntity<?> transfer(
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody TransferRequest request) {
    var result =
        transfers.transfer(
            new TransferMoneyCommand(
                idempotencyKey,
                request.sourceAccountId(),
                request.destinationAccountId(),
                request.currency(),
                request.amount()));
    return result.isLeft()
        ? ApiFailure.of(result.getLeft())
        : ResponseEntity.status(HttpStatus.CREATED).body(TransferResponse.from(result.get()));
  }

  @PostMapping("/{id}/reversal")
  public ResponseEntity<?> reverse(@PathVariable UUID id) {
    var result = transfers.reverse(new ReverseTransferCommand(id));
    return result.isLeft()
        ? ApiFailure.of(result.getLeft())
        : ResponseEntity.status(HttpStatus.CREATED).body(TransferResponse.from(result.get()));
  }

  @GetMapping("/{id}")
  public ResponseEntity<?> get(@PathVariable UUID id) {
    return TransferId.of(id)
        .toOption()
        .flatMap(transfers::find)
        .map(TransferResponse::from)
        .map(response -> ResponseEntity.ok((Object) response))
        .getOrElse(ResponseEntity.notFound().build());
  }
}
