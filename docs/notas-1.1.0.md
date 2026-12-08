# Notas da versão 1.1.0

A 1.1.0 traz o **Time Travel**: consultar uma tabela como ela estava num instante do passado, com `SELECT ... AT` e `BEFORE`. Fica desligado por padrão e cada banco de dados liga o seu. Quem não liga não paga nada. O guia completo está em [time-travel.md](time-travel.md).

Inclui também as correções da [1.0.6](notas-1.0.6.md): `SELECT 1`, `SELECT 'keep alive'` e outros `SELECT` sem `FROM` só com constantes funcionam, que é o que o DataGrip, o DBeaver e os pools de conexão usam para testar a conexão.

O formato dos registros não muda. Um banco de dados criado na 1.0.6 abre na 1.1.0. A primeira abertura cria duas famílias de colunas novas no RocksDB, vazias, para o histórico. **Voltar para uma versão anterior depois disso não foi testado.**

## O que há de novo

```sql
ALTER DATABASE SET TIME TRAVEL true RETENTION 7d;
SELECT * FROM pedido AT (TIMESTAMP => '2026-12-08T10:00:00Z');
SELECT * FROM pedido BEFORE (TIMESTAMP => '2026-12-08T10:00:00Z');
```

- O histórico grava, a cada escrita, a imagem anterior do registro, no mesmo lote atômico. Só existe a partir de quando o recurso é ligado.
- A retenção padrão é de 7 dias (`AXON_TIME_TRAVEL_RETENTION`). Uma coleta em segundo plano apaga o que venceu (`AXON_TIME_TRAVEL_MAINTENANCE_SECONDS`, padrão 60 s).
- Vale no armazenamento em disco (RocksDB) e em memória. Num cluster, líder e seguidores respondem igual, porque usam o carimbo do líder.
- Métricas novas: `axe_time_travel_entries`, `axe_time_travel_bytes`, `axe_time_travel_oldest_entry_timestamp_seconds`, `axe_time_travel_collected_total` e `axe_time_travel_last_collection_timestamp_seconds`.

## Mudanças de comportamento

| Quem é afetado | Na 1.0.6 | Na 1.1.0 |
|---|---|---|
| Quem usa `AT` ou `BEFORE` com `TIMESTAMP` | Erro: o servidor não grava histórico | Com o Time Travel ligado no banco de dados, devolve o passado; desligado, o erro ensina a ligar |
| Quem usa `AT (COMMIT => ...)` ou `STATEMENT` | Erro | Erro: só `TIMESTAMP` existe |
| Quem lê `INFO FOR DATABASE` | Resposta sem `time_travel` | Igual, até o recurso ser ligado; ligado, traz `time_travel` com `enabled`, `since` e `retention_ms` |

## Custo

Desligado, a escrita não muda: cada commit consulta um conjunto vazio de bancos de dados com histórico. Ligado, cada registro alterado custa uma leitura do valor anterior e duas gravações pequenas, e o histórico ocupa disco durante a retenção. Em máquina dedicada do GCP (c2d-standard-8), a vazão de escrita com o recurso ligado ficou de 7% a 24% abaixo da desligada, conforme o número de escritores; os números estão em [escala-e-durabilidade.md](escala-e-durabilidade.md#custo-de-escrita-do-time-travel-110). O custo da escrita com o recurso desligado não foi medido em separado.

## Limites que continuam

- Tabelas particionadas por tempo ficam de fora. `LIVE SELECT`, `EXPLAIN` e `DATABASE LINK` recusam `AT` e `BEFORE`.
- O backup lógico não inclui o histórico. Um nó que instala um snapshot do líder, faz uma restauração lógica ou reaplica um journal só tem histórico a partir daí (o "piso" do nó).
- Uma consulta no passado lê a tabela inteira, sem índice.
- Os limites da [1.0.5](notas-1.0.5.md#limites-que-continuam) continuam valendo.
