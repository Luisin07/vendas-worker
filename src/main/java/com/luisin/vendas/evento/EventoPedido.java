package com.luisin.vendas.evento;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

// ===== BLOCO 1: evento_recebido (campo faltando é mensagem inválida) =====
public record EventoPedido(
        UUID eventId,
        Tipo tipo,
        Long pedidoId,
        BigDecimal total,
        LocalDate dataPedido) {

    public enum Tipo {
        PEDIDO_CRIADO,
        PEDIDO_CANCELADO
    }

    public EventoPedido {
        Objects.requireNonNull(eventId, "eventId é obrigatório");
        Objects.requireNonNull(tipo, "tipo é obrigatório");
        Objects.requireNonNull(pedidoId, "pedidoId é obrigatório");
        Objects.requireNonNull(total, "total é obrigatório");
        Objects.requireNonNull(dataPedido, "dataPedido é obrigatório");
    }
}