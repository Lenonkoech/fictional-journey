package com.LedgerFlow.infrastructure.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "ledgerflow.rabbit.enabled", havingValue = "true")
@EnableRabbit
public class RabbitOutboxConfiguration {
  @Bean
  DirectExchange ledgerFlowExchange() {
    return new DirectExchange("ledgerflow.events");
  }

  @Bean
  Queue transferEventsQueue() {
    return new Queue("ledgerflow.transfer.events", true);
  }

  @Bean
  Binding transferEventsBinding(Queue transferEventsQueue, DirectExchange ledgerFlowExchange) {
    return BindingBuilder.bind(transferEventsQueue)
        .to(ledgerFlowExchange)
        .with("transfer.reversed");
  }
}
