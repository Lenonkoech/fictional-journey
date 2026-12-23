package com.LedgerFlow.api;

import com.LedgerFlow.api.dto.AccountMoneyRequest;
import com.LedgerFlow.api.dto.AccountResponse;
import com.LedgerFlow.api.dto.CreateAccountRequest;
import com.LedgerFlow.application.command.AccountMoneyCommand;
import com.LedgerFlow.application.command.CreateAccountCommand;
import com.LedgerFlow.application.error.ApplicationErrors;
import com.LedgerFlow.application.usecase.AccountUseCases;
import com.LedgerFlow.domain.account.Account;
import com.LedgerFlow.domain.account.AccountId;
import io.vavr.control.Either;
import io.vavr.control.Option;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {
  private final AccountUseCases accounts;

  public AccountController(AccountUseCases accounts) {
    this.accounts = accounts;
  }

  @PostMapping
  public ResponseEntity<?> create(@Valid @RequestBody CreateAccountRequest request) {
    var result =
        accounts.create(
            new CreateAccountCommand(
                request.name(), request.type(), request.currency(), request.overdraftLimit()));
    return result.isLeft()
        ? ApiFailure.of(result.getLeft())
        : ResponseEntity.status(HttpStatus.CREATED).body(AccountResponse.from(result.get()));
  }

  @GetMapping("/{id}")
  public ResponseEntity<?> get(@PathVariable UUID id) {
    Option<AccountResponse> response =
        AccountId.create(id).toOption().flatMap(accounts::find).map(AccountResponse::from);
    return response
        .map(value -> ResponseEntity.ok((Object) value))
        .getOrElse(ResponseEntity.notFound().build());
  }

  @PostMapping("/{id}/deposits")
  public ResponseEntity<?> deposit(
      @PathVariable UUID id, @Valid @RequestBody AccountMoneyRequest request) {
    return moneyResponse(accounts.deposit(new AccountMoneyCommand(id, request.amount())));
  }

  @PostMapping("/{id}/withdrawals")
  public ResponseEntity<?> withdraw(
      @PathVariable UUID id, @Valid @RequestBody AccountMoneyRequest request) {
    return moneyResponse(accounts.withdraw(new AccountMoneyCommand(id, request.amount())));
  }

  private static ResponseEntity<?> moneyResponse(Either<ApplicationErrors, Account> result) {
    return result.isLeft()
        ? ApiFailure.of(result.getLeft())
        : ResponseEntity.ok(AccountResponse.from(result.get()));
  }
}
