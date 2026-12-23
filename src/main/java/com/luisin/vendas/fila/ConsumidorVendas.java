package com.luisin.vendas.fila;

import com.luisin.vendas.evento.EventoPedido;
import com.luisin.vendas.service.ReceitaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Component
public class ConsumidorVendas {

    // ===== BLOCO 1: dependencias =====
    private static final Logger log = LoggerFactory.getLogger(ConsumidorVendas.class);

    private final SqsClient sqs;
    private final ReceitaService receita;
    private final ObjectMapper json;
    private final String fila;
    private final int esperaSegundos;
    private final int visibilidadeSegundos;

    public ConsumidorVendas(SqsClient sqs, ReceitaService receita, ObjectMapper json,
                            @Value("${fila.url}") String fila,
                            @Value("${fila.espera-segundos}") int esperaSegundos,
                            @Value("${fila.visibilidade-segundos}") int visibilidadeSegundos) {
        this.sqs = sqs;
        this.receita = receita;
        this.json = json;
        this.fila = fila;
        this.esperaSegundos = esperaSegundos;
        this.visibilidadeSegundos = visibilidadeSegundos;
    }

    // ===== BLOCO 2: consome_ate_esvaziar =====
    @Scheduled(fixedDelayString = "${fila.intervalo-ms:1000}")
    public void consumir() {
        try {
            boolean veioMensagem = true;
            while (veioMensagem) {
                veioMensagem = consumirUma();
            }
        } catch (SdkException erro) {
            log.warn("Fila indisponível, tentando de novo: {}", erro.toString());
        }
    }

    // ===== BLOCO 3: recebe_uma (espera até 20 s por mensagem) =====
    public boolean consumirUma() {
        List<Message> mensagens = sqs.receiveMessage(pedido -> pedido
                .queueUrl(fila)
                .maxNumberOfMessages(1)
                .waitTimeSeconds(esperaSegundos)
                .visibilityTimeout(visibilidadeSegundos)).messages();
        if (mensagens.isEmpty()) {
            return false;
        }
        processar(mensagens.get(0));
        return true;
    }

    // ===== BLOCO 4: processa_e_apaga (só apaga depois do commit) =====
    private void processar(Message mensagem) {
        try {
            EventoPedido evento = json.readValue(mensagem.body(), EventoPedido.class);
            boolean novo = receita.registrar(evento);
            log.info("Evento {} do pedido {}: {}", evento.eventId(), evento.pedidoId(), novo ? "aplicado" : "repetido, ignorado");
        } catch (RuntimeException erro) {
            log.warn("Mensagem {} falhou e não será apagada: {}", mensagem.messageId(), erro.toString());
            return;
        }
        sqs.deleteMessage(apagar -> apagar.queueUrl(fila).receiptHandle(mensagem.receiptHandle()));
    }
}