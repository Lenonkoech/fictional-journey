package com.LedgerFlow.api;

import com.LedgerFlow.api.dto.ApiErrorResponse;
import com.LedgerFlow.application.error.ApplicationErrors;
import com.LedgerFlow.domain.account.AccountErrors;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

final class ApiFailure {
  private ApiFailure() {}

  static ResponseEntity<ApiErrorResponse> of(ApplicationErrors error) {
    HttpStatus status = HttpStatus.UNPROCESSABLE_ENTITY;
    if (error instanceof ApplicationErrors.AccountNotFound
        || error instanceof ApplicationErrors.TransferNotFound
        || error instanceof ApplicationErrors.LedgerNotFound) {
      status = HttpStatus.NOT_FOUND;
    } else if (error instanceof ApplicationErrors.IdempotencyConflict
        || error instanceof ApplicationErrors.TransferAlreadyProcessed
        || error instanceof ApplicationErrors.TransferCannotBeReversed) {
      status = HttpStatus.CONFLICT;
    } else if (error instanceof ApplicationErrors.InvalidIdentifier
        || error instanceof ApplicationErrors.InvalidMoney
        || error instanceof ApplicationErrors.InvalidTransfer
        || error instanceof ApplicationErrors.InvalidAccount) {
      status = HttpStatus.BAD_REQUEST;
    }
    String code = error.getClass().getSimpleName();
    return ResponseEntity.status(status).body(new ApiErrorResponse(code, message(error)));
  }

  private static String message(ApplicationErrors error) {
    if (error instanceof ApplicationErrors.AccountNotFound(UUID accountId)) {
      return "Account not found: " + accountId;
    }
    if (error instanceof ApplicationErrors.TransferNotFound(UUID transferId)) {
      return "Transfer not found: " + transferId;
    }
    if (error instanceof ApplicationErrors.IdempotencyConflict(String idempotencyKey)) {
      return "Idempotency key is already associated with a different request: " + idempotencyKey;
    }
    if (error instanceof ApplicationErrors.TransferAlreadyProcessed(String idempotencyKey)) {
      return "Transfer previously failed: " + idempotencyKey;
    }
    if (error instanceof ApplicationErrors.TransferCannotBeReversed(String reason)) {
      return reason;
    }
    if (error instanceof ApplicationErrors.AccountOperationFailed(AccountErrors failed)) {
      return "Account operation rejected: " + failed.getClass().getSimpleName();
    }
    return "The requested operation could not be completed";
  }
}
