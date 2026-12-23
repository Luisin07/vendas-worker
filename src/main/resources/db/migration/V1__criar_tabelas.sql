-- ===== BLOCO 1: cria_eventos_processados (a chave primária barra repetido) =====
CREATE TABLE eventos_processados (
    event_id      UUID        PRIMARY KEY,
    tipo          VARCHAR(50) NOT NULL,
    processado_em TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ===== BLOCO 2: cria_receita_diaria (uma linha por dia) =====
CREATE TABLE receita_diaria (
    data    DATE           PRIMARY KEY,
    receita NUMERIC(14, 2) NOT NULL,
    pedidos INTEGER        NOT NULL
);