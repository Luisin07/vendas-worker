package com.luisin.vendas;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    // ===== BLOCO 1: postgres_descartavel =====
    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:16-alpine");
    }

    // ===== BLOCO 2: localstack_descartavel (mesma versão do Compose) =====
    @Bean
    LocalStackContainer localstack() {
        return new LocalStackContainer("localstack/localstack:4.14.0").withServices("sqs");
    }
}