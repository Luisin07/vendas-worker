# vendas-worker

[![CI](https://github.com/Luisin07/vendas-worker/actions/workflows/ci.yml/badge.svg)](https://github.com/Luisin07/vendas-worker/actions/workflows/ci.yml)

Worker em **Java 21 + Spring Boot 4** que lê eventos de pedido de uma fila SQS e calcula a receita de cada dia. Os eventos vêm da [pedidos-api](https://github.com/Luisin07/pedidos-api).

```mermaid
flowchart LR
    P[pedidos-api] --> S[SNS pedidos-eventos]
    S --> F[SQS vendas-pedidos]
    F --> W[vendas-worker]
    F -->|3 falhas| D[DLQ]
    W --> R[(receita_diaria)]
    C[Cliente] -->|GET /vendas/receita| W
```

## Como rodar

O jeito mais fácil é subir o sistema inteiro pelo Compose da [pedidos-api](https://github.com/Luisin07/pedidos-api#como-rodar), que constrói este worker direto do GitHub:

```bash
git clone https://github.com/Luisin07/pedidos-api.git
cd pedidos-api
API_PROFILE=fake docker compose --profile completo up -d --build
```

## Endpoint

`GET /vendas/receita?data=2026-12-23`

```json
{ "data": "2026-12-23", "receita": 130.00, "pedidos": 2 }
```

Dia sem venda devolve zero.

## Como funciona

1. Espera mensagem na fila por até 20 segundos (long polling), uma por vez.
2. Numa transação só, grava o `eventId` em `eventos_processados` e soma ou subtrai na `receita_diaria`.
3. Só apaga a mensagem da fila depois do commit.

## Decisões técnicas

- **Evento repetido não soma duas vezes.** A SQS pode entregar a mesma mensagem mais de uma vez. O `INSERT ... ON CONFLICT DO NOTHING` insere 0 linhas quando o `eventId` já existe, e aí nada é somado. Como a anotação e a soma estão na mesma transação, não existe meio-termo.
- **Apagar só depois do commit.** Se o worker cair no meio, a mensagem volta para a fila em 30 segundos. O pior caso é processar de novo, e isso já está coberto.
- **Mensagem inválida não trava a fila.** JSON quebrado, campo faltando ou tipo desconhecido não são apagados. Depois de 3 entregas, a SQS move a mensagem para a DLQ, e as boas continuam sendo processadas.
- **SQL direto, sem JPA.** São dois comandos, e o `ON CONFLICT` é a regra de negócio. Escondê-lo atrás de um ORM só atrapalharia a leitura.

## Testes

4 testes com PostgreSQL e LocalStack reais, via Testcontainers:

- a mesma mensagem duas vezes soma uma vez só;
- JSON quebrado vai para a DLQ depois de 3 entregas, e a mensagem boa seguinte é processada;
- o mesmo com um tipo de evento desconhecido;
- cancelamento que chega antes da criação termina com a receita certa.

```bash
./mvnw verify
```

## Limitações conhecidas

- A fila padrão não garante ordem. Se o cancelamento chegar antes da criação, a receita fica errada até a outra mensagem chegar.
- Se o banco ficar fora por mais de um minuto e meio, mensagens boas também falham 3 vezes e vão para a DLQ. Devolvê-las para a fila é seguro, porque evento repetido não soma, mas hoje isso é feito na mão.
- `eventos_processados` cresce sem limpeza.
- O endpoint não tem autenticação. Isso fica para o futuro gateway.