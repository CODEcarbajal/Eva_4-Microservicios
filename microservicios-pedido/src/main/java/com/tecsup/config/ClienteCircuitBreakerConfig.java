package com.tecsup.config;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class ClienteCircuitBreakerConfig {
    private static final Logger logger = LoggerFactory.getLogger(ClienteCircuitBreakerConfig.class);

    @Bean
    CircuitBreaker clienteCircuitBreaker() {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
            .slidingWindowSize(4)
            .minimumNumberOfCalls(2)
            .failureRateThreshold(50)
            .waitDurationInOpenState(Duration.ofSeconds(5))
            .permittedNumberOfCallsInHalfOpenState(1)
            .recordExceptions(FeignException.class)
            .ignoreExceptions(FeignException.NotFound.class)
            .build();

        CircuitBreaker breaker = CircuitBreaker.of("cliente-service", config);
        breaker.getEventPublisher().onStateTransition(event ->
            logger.info("Circuit Breaker {}: {}", breaker.getName(), event.getStateTransition().name()));
        return breaker;
    }
}
