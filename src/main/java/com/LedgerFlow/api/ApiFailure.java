package com.LedgerFlow.api;

import com.LedgerFlow.api.dto.ApiErrorResponse;
import com.LedgerFlow.application.error.ApplicationErrors;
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
    if (error instanceof ApplicationErrors.AccountNotFound notFound) {
      return "Account not found: " + notFound.accountId();
    }
    if (error instanceof ApplicationErrors.TransferNotFound notFound) {
      return "Transfer not found: " + notFound.transferId();
    }
    if (error instanceof ApplicationErrors.IdempotencyConflict conflict) {
      return "Idempotency key is already associated with a different request: "
          + conflict.idempotencyKey();
    }
    if (error instanceof ApplicationErrors.TransferAlreadyProcessed processed) {
      return "Transfer previously failed: " + processed.idempotencyKey();
    }
    if (error instanceof ApplicationErrors.TransferCannotBeReversed reversed) {
      return reversed.reason();
    }
    return "The requested operation could not be completed";
  }
}
