package com.luisin.vendas.fila;

import com.luisin.vendas.TestcontainersConfiguration;
import com.luisin.vendas.config.FilaConfig;
import com.luisin.vendas.service.ReceitaService;
import com.luisin.vendas.service.ReceitaService.ReceitaDoDia;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.localstack.LocalStackContainer;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ConsumidorVendasTest {

    // ===== BLOCO 1: fila_real_no_localstack (uma fila nova por teste) =====
    private static final LocalDate DIA = LocalDate.of(2026, 12, 23);

    @Autowired
    private LocalStackContainer localstack;

    @Autowired
    private ReceitaService receita;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private JdbcTemplate jdbc;

    private SqsClient sqs;
    private String fila;
    private String dlq;
    private ConsumidorVendas consumidor;

    @BeforeEach
    void prepararCenario() {
        jdbc.update("DELETE FROM eventos_processados");
        jdbc.update("DELETE FROM receita_diaria");
        sqs = new FilaConfig().sqsClient(localstack.getEndpoint().toString(), "us-east-1");

        String nome = "vendas-" + UUID.randomUUID();
        dlq = sqs.createQueue(nova -> nova.queueName(nome + "-dlq")).queueUrl();
        String dlqArn = sqs.getQueueAttributes(consulta -> consulta
                        .queueUrl(dlq).attributeNames(QueueAttributeName.QUEUE_ARN))
                .attributes().get(QueueAttributeName.QUEUE_ARN);
        String politica = "{\"deadLetterTargetArn\":\"" + dlqArn + "\",\"maxReceiveCount\":\"3\"}";
        fila = sqs.createQueue(nova -> nova.queueName(nome)
                .attributes(Map.of(QueueAttributeName.REDRIVE_POLICY, politica))).queueUrl();

        consumidor = new ConsumidorVendas(sqs, receita, json, fila, 1, 1);
    }

    @AfterEach
    void desligar() {
        sqs.close();
    }

    private void enviar(String corpo) {
        sqs.sendMessage(mensagem -> mensagem.queueUrl(fila).messageBody(corpo));
    }

    private String evento(UUID eventId, String tipo) {
        return """
                {"eventId":"%s","tipo":"%s","pedidoId":42,"total":189.90,
                 "dataPedido":"2026-12-23","ocorridoEm":"2026-12-24T01:03:00Z"}
                """.formatted(eventId, tipo);
    }

    private List<Message> mensagensNaDlq() {
        return sqs.receiveMessage(pedido -> pedido
                .queueUrl(dlq).waitTimeSeconds(1).visibilityTimeout(0)).messages();
    }

    private void conferirReceita(String valor, int pedidos) {
        ReceitaDoDia dia = receita.consultar(DIA);
        assertThat(dia.receita()).isEqualByComparingTo(valor);
        assertThat(dia.pedidos()).isEqualTo(pedidos);
    }

    // ===== BLOCO 2: duplicata (mesmo eventId soma uma vez) =====
    @Test
    void mesmaMensagemDuasVezesSomaUmaVezSo() {
        String corpo = evento(UUID.randomUUID(), "PEDIDO_CRIADO");
        enviar(corpo);
        enviar(corpo);

        assertThat(consumidor.consumirUma()).isTrue();
        assertThat(consumidor.consumirUma()).isTrue();
        assertThat(consumidor.consumirUma()).isFalse();

        conferirReceita("189.90", 1);
        assertThat(mensagensNaDlq()).isEmpty();
    }

    // ===== BLOCO 3: dlq (3 entregas, sem travar a fila) =====
    @ParameterizedTest
    @ValueSource(strings = {
            "{isto não é json",
            "{\"eventId\":\"7b0e7f0e-5f0c-4a39-9f0e-2f4f0a1f7c11\",\"tipo\":\"TIPO_NOVO\",\"pedidoId\":1,\"total\":10,\"dataPedido\":\"2026-12-23\"}"
    })
    void mensagemInvalidaVaiParaDlqDepoisDe3TentativasEABoaEProcessada(String invalida) {
        enviar(invalida);
        enviar(evento(UUID.randomUUID(), "PEDIDO_CRIADO"));

        int entregas = 0;
        List<Message> naDlq = List.of();
        for (int rodada = 0; rodada < 20 && naDlq.isEmpty(); rodada++) {
            if (consumidor.consumirUma()) {
                entregas++;
            } else {
                naDlq = mensagensNaDlq();
            }
        }

        assertThat(naDlq).hasSize(1);
        assertThat(naDlq.get(0).body()).isEqualTo(invalida);
        assertThat(entregas).isEqualTo(4);
        conferirReceita("189.90", 1);
    }

    // ===== BLOCO 4: ordem_trocada (cancelamento pode chegar antes) =====
    @Test
    void cancelamentoAntesDaCriacaoTerminaEmZero() {
        enviar(evento(UUID.randomUUID(), "PEDIDO_CANCELADO"));
        assertThat(consumidor.consumirUma()).isTrue();
        conferirReceita("-189.90", -1);

        enviar(evento(UUID.randomUUID(), "PEDIDO_CRIADO"));
        assertThat(consumidor.consumirUma()).isTrue();
        conferirReceita("0.00", 0);
    }
}