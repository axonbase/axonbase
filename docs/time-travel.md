# Time Travel: consultar os dados como eram

O Time Travel deixa `SELECT` ler uma tabela como ela estava num instante do passado. Fica **desligado por padrão**, e cada banco de dados liga o seu. Com ele desligado, nada é gravado a mais e a escrita não custa nada.

## Ligar e desligar

```sql
USE loja principal;
ALTER DATABASE SET TIME TRAVEL true;                  -- guarda 7 dias
ALTER DATABASE SET TIME TRAVEL true RETENTION 30d;    -- guarda 30 dias
ALTER DATABASE SET TIME TRAVEL false;                 -- para de guardar; a próxima coleta apaga o histórico
INFO FOR DATABASE;                                    -- com ele ligado, mostra time_travel: enabled, since, retention_ms
```

- A duração aceita `ms`, `s`, `m`, `h`, `d` e `w`. Sem `RETENTION`, vale a variável `AXON_TIME_TRAVEL_RETENTION` (padrão `7d`).
- A instrução exige papel de administrador, vale para o banco de dados em uso e é gravada no plano de controle: sobrevive a reinício e vale nos nós do cluster.
- O histórico só existe **a partir de quando foi ligado**. O campo `since` de `INFO FOR DATABASE` mostra desde quando. Há uma folga de 5 segundos entre ligar e o histórico valer, para que os nós de um cluster comecem a gravar juntos.
- Ligar de novo um banco de dados que já está ligado só muda a retenção.

## Consultar

```sql
SELECT * FROM pedido AT (TIMESTAMP => '2026-12-08T10:00:00Z');
SELECT * FROM pedido:100 AT (TIMESTAMP => 1765188000000);
SELECT count() FROM pedido AT (TIMESTAMP => '2026-12-08T10:00:00Z') WHERE status = 'pago';
SELECT * FROM pedido BEFORE (TIMESTAMP => '2026-12-08T10:00:00Z');
```

- `AT` devolve o estado **incluindo** o instante pedido; `BEFORE` devolve o estado **antes** dele.
- O instante pode ser um datetime, um texto ISO ou um número em milissegundos desde 1970.
- A cláusula vem logo depois da tabela, antes de `WHERE`.
- Registros apagados depois do instante aparecem; registros criados depois dele não.
- Subconsultas com `AT` leem o instante delas. Uma subconsulta sem `AT`, dentro de uma consulta com `AT`, lê o mesmo instante da consulta.
- Os índices não servem ao passado: a consulta lê a tabela inteira como ela era, então é mais lenta que a mesma consulta no presente.

## Erros que você pode ver

| Mensagem | O que fazer |
|---|---|
| "o Time Travel está desligado neste banco de dados" | Ligar com `ALTER DATABASE SET TIME TRAVEL true` |
| "o histórico deste banco de dados só vale a partir de ..." | O instante é anterior a quando o histórico começou (ou ao piso do nó, veja abaixo) |
| "o instante pedido está no futuro" | Pedir um instante que já passou |
| "AT/BEFORE com COMMIT ainda não é suportado" | Só `TIMESTAMP` existe nesta versão |
| "o Time Travel ainda não funciona em tabela particionada" | Tabelas particionadas por tempo ficam de fora |

`LIVE SELECT`, `EXPLAIN` e consultas por `DATABASE LINK` recusam `AT` e `BEFORE`.

## Como funciona e quanto custa

Com o recurso ligado, cada escrita grava, no mesmo lote atômico, a **imagem anterior** de cada registro (ou a marca de que ele não existia), com o carimbo do commit. O estado de um registro no instante T é a imagem anterior da primeira alteração depois de T; sem alteração depois de T, vale o valor atual.

- O custo é uma leitura do valor anterior e duas gravações pequenas por registro alterado, só nos bancos de dados ligados. Em máquina dedicada do GCP, a vazão de escrita ligada ficou de 7% a 24% abaixo da desligada; veja [escala-e-durabilidade.md](escala-e-durabilidade.md#custo-de-escrita-do-time-travel-110).
- O histórico ocupa disco: cada alteração guarda uma cópia do registro anterior durante a retenção. Acompanhe pelas métricas.
- O armazenamento em disco (RocksDB) e o em memória (`--path memory`) guardam o histórico. O armazenamento WAL (Write-Ahead Log) legado não guarda.

## Retenção e coleta

Uma coleta em segundo plano apaga as entradas mais velhas que a retenção de cada banco de dados, e tudo o que sobrou de um banco de dados que desligou o recurso. Cada nó coleta o próprio histórico.

| Variável | Padrão | Efeito |
|---|---|---|
| `AXON_TIME_TRAVEL_RETENTION` | `7d` | Retenção quando o `ALTER DATABASE` não informa `RETENTION` |
| `AXON_TIME_TRAVEL_MAINTENANCE_SECONDS` | `60` | Intervalo entre as coletas; `0` desliga a coleta |

Métricas no `/metrics`: `axe_time_travel_entries`, `axe_time_travel_bytes`, `axe_time_travel_oldest_entry_timestamp_seconds`, `axe_time_travel_collected_total` e `axe_time_travel_last_collection_timestamp_seconds`.

## Cluster, backup e restauração

- O histórico usa o carimbo do relógio híbrido (HLC, Hybrid Logical Clock) que o líder põe em cada lote, igual em todos os nós. Uma consulta a um instante dá a mesma resposta em qualquer nó.
- Um nó que **instala um snapshot** do líder, uma **restauração lógica** ou uma **reaplicação de journal** não recebe as imagens anteriores desse trecho. Esse nó sobe um **piso** (gravado em disco): consulta a instante anterior ao piso dá o erro "só vale a partir de", em vez de uma resposta incompleta. `INFO FOR DATABASE` mostra o `since` já subido até o piso do nó.
- O **backup físico** copia o histórico junto. O **backup lógico** (exportação por `/admin` e S3) **não** inclui o histórico: depois de uma restauração lógica o histórico recomeça vazio.
- A restauração a um ponto no tempo (PITR, Point-In-Time Recovery) reaplica o journal sem as imagens anteriores, então o piso do nó acompanha o instante restaurado.

## Limites desta versão

- Só o seletor `TIMESTAMP`. `COMMIT` e `STATEMENT` ficam para uma versão futura.
- Tabelas particionadas por tempo (`PARTITION`) não têm histórico.
- `PERMISSIONS` e as Data Rules valem como estão hoje sobre os registros do passado.
- Uma consulta no passado lê a tabela inteira (sem índice).
