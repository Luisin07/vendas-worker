package com.luisin.vendas.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.SqsClientBuilder;

import java.net.URI;

@Configuration
public class FilaConfig {

    // ===== BLOCO 1: cliente_sqs (endpoint vazio usa a AWS real) =====
    @Bean
    public SqsClient sqsClient(
            @Value("${aws.endpoint}") String endpoint,
            @Value("${aws.regiao}") String regiao) {
        SqsClientBuilder cliente = SqsClient.builder().region(Region.of(regiao));

        if (!endpoint.isBlank()) {
            cliente.endpointOverride(URI.create(endpoint));
            cliente.credentialsProvider(StaticCredentialsProvider.create(
                    AwsBasicCredentials.create("test", "test")));
        }
        return cliente.build();
    }

    // ===== BLOCO 2: liga_consumidor (testes desligam com jobs.habilitados=false) =====
    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(name = "jobs.habilitados", havingValue = "true", matchIfMissing = true)
    static class Agendamento {
    }
}