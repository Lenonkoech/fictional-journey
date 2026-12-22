package com.LedgerFlow.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.LedgerFlow.application.command.AccountMoneyCommand;
import com.LedgerFlow.application.command.CreateAccountCommand;
import com.LedgerFlow.application.command.TransferMoneyCommand;
import com.LedgerFlow.application.port.AccountRepository;
import com.LedgerFlow.application.usecase.AccountUseCases;
import com.LedgerFlow.application.usecase.TransferUseCases;
import com.LedgerFlow.domain.account.Account;
import com.LedgerFlow.domain.account.AccountId;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {"spring.flyway.enabled=true"})
class LedgerFlowPostgresIntegrationTest {
  @Container
  static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>("postgres:17-alpine")
          .withDatabaseName("ledgerflow")
          .withUsername("ledgerflow")
          .withPassword("ledgerflow");

  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    registry.add("ledgerflow.redis.enabled", () -> false);
    registry.add("ledgerflow.rabbit.enabled", () -> false);
  }

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired AccountUseCases accountUseCases;
  @Autowired TransferUseCases transferUseCases;
  @Autowired AccountRepository accounts;
  @Autowired JdbcTemplate jdbc;

  @Test
  void restTransferIsIdempotentAtomicAndProducesAnOutboxEvent() throws Exception {
    Account source = account("API source", new BigDecimal("500"));
    Account destination = account("API destination", BigDecimal.ZERO);
    String request =
        """
        {"sourceAccountId":"%s","destinationAccountId":"%s","currency":"KES","amount":125.25}
        """
            .formatted(source.id().value(), destination.id().value());

    String first =
        mvc.perform(
                post("/api/v1/transfers")
                    .header("Idempotency-Key", "api-idempotent")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(request))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("POSTED"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    mvc.perform(
            post("/api/v1/transfers")
                .header("Idempotency-Key", "api-idempotent")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(json.readTree(first).get("id").asText()));

    mvc.perform(get("/api/v1/accounts/{id}", source.id().value()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.balance.amount").value(374.75));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from transfers where idempotency_key = 'api-idempotent'",
                Long.class))
        .isEqualTo(1);
    UUID transferId = UUID.fromString(json.readTree(first).get("id").asText());
    assertThat(
            jdbc.queryForObject(
                """
                select count(*) from ledger_entries where ledger_transaction_id =
                  (select ledger_transaction_id from transfers where id = ?)
                """,
                Long.class,
                transferId))
        .isEqualTo(2);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from outbox_events where aggregate_id = ?",
                Long.class,
                transferId))
        .isEqualTo(1);
  }

  @Test
  void concurrentDuplicateKeysPostOnlyOneTransfer() throws Exception {
    Account source = account("Concurrent source", new BigDecimal("100"));
    Account destination = account("Concurrent destination", BigDecimal.ZERO);
    TransferMoneyCommand command =
        new TransferMoneyCommand(
            "concurrent-" + UUID.randomUUID(),
            source.id().value(),
            destination.id().value(),
            Currency.getInstance("KES"),
            BigDecimal.TEN);
    var executor = Executors.newFixedThreadPool(8);
    try {
      List<Callable<Boolean>> attempts = new ArrayList<>();
      for (int index = 0; index < 8; index++) {
        attempts.add(() -> transferUseCases.transfer(command).isRight());
      }
      var futures = executor.invokeAll(attempts, 20, TimeUnit.SECONDS);
      assertThat(futures)
          .allSatisfy(future -> {
            assertThat(future.isDone()).isTrue();
            assertThat(future.get()).isTrue();
          });
      assertThat(
              jdbc.queryForObject(
                  "select count(*) from transfers where idempotency_key = ?",
                  Long.class,
                  command.idempotencyKey()))
          .isEqualTo(1);
      assertThat(accounts.findById(source.id()).get().balance().getAmount())
          .isEqualByComparingTo("90");
    } finally {
      executor.shutdownNow();
    }
  }

  @Test
  void createAccountEndpointReturnsThePersistedValue() throws Exception {
    var response =
        mvc.perform(
                post("/api/v1/accounts")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"name\":\"API account\",\"currency\":\"KES\",\"type\":\"CHECKING\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("API account"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    JsonNode body = json.readTree(response);

    assertThat(
            accounts
                .findById(AccountId.create(UUID.fromString(body.get("id").asText())).get())
                .isDefined())
        .isTrue();
  }

  private Account account(String name, BigDecimal startingBalance) {
    Account account =
        accountUseCases
            .create(
                new CreateAccountCommand(name, null, Currency.getInstance("KES"), BigDecimal.ZERO))
            .get();
    if (startingBalance.signum() > 0) {
      account =
          accountUseCases
              .deposit(new AccountMoneyCommand(account.id().value(), startingBalance))
              .get();
    }
    return account;
  }
}
