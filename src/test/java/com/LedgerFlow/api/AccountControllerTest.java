package com.LedgerFlow.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.LedgerFlow.application.usecase.AccountUseCases;
import com.LedgerFlow.domain.account.Account;
import io.vavr.control.Either;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AccountControllerTest {
  private AccountUseCases accounts;
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    accounts = mock(AccountUseCases.class);
    mvc =
        MockMvcBuilders.standaloneSetup(new AccountController(accounts))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();
  }

  @Test
  void createsAnAccountThroughTheApplicationUseCase() throws Exception {
    Account account =
        Account.create(
                "Wallet",
                Currency.getInstance("KES"),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC))
            .get();
    when(accounts.create(any())).thenReturn(Either.right(account));

    mvc.perform(
            post("/api/v1/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Wallet\",\"currency\":\"KES\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(account.id().value().toString()))
        .andExpect(jsonPath("$.balance.amount").value(0));
  }

  @Test
  void rejectsMalformedTransportInput() throws Exception {
    mvc.perform(
            post("/api/v1/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\" \",\"currency\":\"KES\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("validation_error"));
  }

  @Test
  void exposesDepositsAndWithdrawalsAsAccountCommands() throws Exception {
    Account account =
        Account.create(
                "Wallet",
                Currency.getInstance("KES"),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC))
            .get();
    when(accounts.deposit(any())).thenReturn(Either.right(account));

    mvc.perform(
            post("/api/v1/accounts/{id}/deposits", account.id().value())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":20}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(account.id().value().toString()));
  }
}
