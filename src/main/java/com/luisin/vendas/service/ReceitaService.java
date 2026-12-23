package com.luisin.vendas.service;

import com.luisin.vendas.evento.EventoPedido;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

@Service
public class ReceitaService {

    // ===== BLOCO 1: dependencias =====
    private final JdbcClient jdbc;

    public ReceitaService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record ReceitaDoDia(LocalDate data, BigDecimal receita, int pedidos) {
    }

    // ===== BLOCO 2: registra_evento (repetido insere 0 linhas, não soma) =====
    @Transactional
    public boolean registrar(EventoPedido evento) {
        int inseridos = jdbc.sql("""
                        INSERT INTO eventos_processados (event_id, tipo)
                        VALUES (:eventId, :tipo)
                        ON CONFLICT (event_id) DO NOTHING
                        """)
                .param("eventId", evento.eventId())
                .param("tipo", evento.tipo().name())
                .update();
        if (inseridos == 0) {
            return false;
        }
        switch (evento.tipo()) {
            case PEDIDO_CRIADO -> somar(evento.dataPedido(), evento.total(), 1);
            case PEDIDO_CANCELADO -> somar(evento.dataPedido(), evento.total().negate(), -1);
        }
        return true;
    }

    // ===== BLOCO 3: soma_no_dia (cria a linha ou acumula) =====
    private void somar(LocalDate data, BigDecimal valor, int pedidos) {
        jdbc.sql("""
                        INSERT INTO receita_diaria (data, receita, pedidos)
                        VALUES (:data, :valor, :pedidos)
                        ON CONFLICT (data) DO UPDATE
                           SET receita = receita_diaria.receita + EXCLUDED.receita,
                               pedidos = receita_diaria.pedidos + EXCLUDED.pedidos
                        """)
                .param("data", data)
                .param("valor", valor)
                .param("pedidos", pedidos)
                .update();
    }

    // ===== BLOCO 4: consulta_dia (sem venda devolve zero) =====
    public ReceitaDoDia consultar(LocalDate data) {
        return jdbc.sql("SELECT data, receita, pedidos FROM receita_diaria WHERE data = :data")
                .param("data", data)
                .query((linha, numero) -> new ReceitaDoDia(
                        linha.getObject("data", LocalDate.class),
                        linha.getBigDecimal("receita"),
                        linha.getInt("pedidos")))
                .optional()
                .orElse(new ReceitaDoDia(data, BigDecimal.ZERO, 0));
    }
}