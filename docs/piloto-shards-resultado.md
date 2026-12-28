# Resultado da carga pequena do piloto de shards

Rodada de 28/12/2026 no GCP (Google Cloud Platform), com o [plano do piloto](plano-piloto-shards.md) como referência. **12 critérios aprovados e 1 reprovado (disco)**, confirmado numa segunda rodada de 2 horas. O recurso continua experimental.

## Arranjo

- Quatro VMs (Virtual Machines) `c2d-standard-4`: três com um nó do shard `s0` e um do shard `s1` cada, e uma com o gateway e o gerador.
- 200 escritas por segundo durante 1 hora, 100 assinaturas abertas, líder de `s0` derrubado aos 20 minutos e o de `s1` aos 40.
- O gateway rodou com `AXON_GATEWAY_DEADLINE_MS=30000` (prazo de 30 segundos por operação).
- O processo derrubado não foi religado: depois de cada queda o shard seguiu com dois nós.

## Critérios

| Critério | Resultado | Medido |
|---|---|---|
| Rodada completa | aprovado | 3600 s |
| Nenhuma escrita confirmada perdida | aprovado | 0 perdidas em 8 conferências |
| Nenhum pedido sem pagamento | aprovado | 0 |
| Conferências sem falha | aprovado | 0 falhas |
| Vencidos somem em até 2 minutos | aprovado | 0 além do prazo em 117 amostras |
| Carga aplicada | aprovado | 719.985 confirmadas de 720.000 |
| Líder derrubado nos dois shards | aprovado | `s0` e `s1` |
| Assinatura de volta em até 10 s | aprovado | 1.778 ms após a queda, no pior caso |
| Toda assinatura recebeu avisos | aprovado | 100 de 100 |
| Avisos fora das janelas de falha | aprovado | 0 faltando de 287.408 |
| Janelas de falha pequenas | aprovado | 585 avisos dentro das janelas |
| p99 (o tempo que 99% dos avisos não ultrapassam) abaixo de 1 s | aprovado | 5 ms |
| Disco estável depois de 30 minutos | **reprovado** | ver abaixo |

Primeira escrita confirmada após a queda do líder: 1.502 ms em `s0` e 739 ms em `s1` (medido, sem meta).

## Disco

O critério reprova quando o maior uso depois do minuto 45 passa em mais de 20% o maior uso entre os minutos 30 e 45. Na rodada de 1 hora o `n2` chegou a 1.283 MB (megabytes). Como só o total tinha sido medido, houve uma segunda rodada.

### Segunda rodada: 2 horas, medindo cada pasta

Mesmo arranjo e mesma carga, com as quedas aos 40 e aos 80 minutos. Os outros critérios passaram de novo: 1.439.978 escritas confirmadas de 1.440.000, nenhuma perdida, 575.432 avisos conferidos sem falta, assinatura de volta em até 1.676 ms e primeira escrita em até 1.338 ms. (O conferidor foi chamado com os mínimos de 1 hora; os números também passam nos mínimos de 2 horas.) O disco reprovou.

Uso no `n2`, em MB:

| Minuto | Total | Log de escrita do RocksDB | Log de replicação de `s0` | Log de replicação de `s1` | Dados e outros | Logs de texto |
|---|---|---|---|---|---|---|
| 10 | 348 | 282 | 31 | 28 | 8 | 0 |
| 30 | 622 | 422 | 100 | 91 | 8 | 0 |
| 50 | 1.160 | 735 | 170 | 154 | 78 | 23 |
| 70 | 1.427 | 853 | 244 | 156 | 103 | 70 |
| 90 | 1.817 | 1.076 | 313 | 156 | 157 | 115 |
| 110 | 2.252 | 1.318 | 383 | 155 | 235 | 160 |
| 120 | 2.275 | 1.318 | 418 | 122 | 235 | 183 |

O que explica o crescimento:

- **Log de escrita do RocksDB** (mais da metade do total). Nesta rodada o motor não definia `max_total_wal_size`, e pela documentação do RocksDB o teto padrão é de quatro vezes a soma dos buffers de escrita, o que aqui dá vários GB (gigabytes) por processo. A parada entre os minutos 110 e 120 é curta demais para indicar que o uso estabilizou.
- **Log de replicação (Raft).** Com os três nós vivos ele é cortado e oscila entre 120 e 160 MB (`s1` no `n2`). Depois que um nó cai, o líder guarda até 1 milhão de entradas para ele (10 vezes `AXON_RAFT_RETAIN_ENTRIES`): foi o que aconteceu com `s0` no `n2` e, no `n3`, com `s1` depois do minuto 80. É o comportamento previsto no código.
- **Dados e outros:** 235 MB aos 120 minutos, parados nos últimos 10.
- **Logs de texto:** crescem sem parar, cerca de 2 MB por minuto, uma linha por requisição, sem rotação.

Não apareceu vazamento: cada parte que cresceu tem uma causa identificada. Mas o disco **não estabiliza em 2 horas** com a configuração atual, e nenhum dos tetos foi visto sendo atingido. Para um piloto, falta confirmar em carga o teto do log de escrita (abaixo), rotacionar os logs de texto e dimensionar o disco para o caso de um nó fora.

### Teto do log de escrita e rodada interrompida

Depois da segunda rodada, o motor passou a limitar o log de escrita do RocksDB a 512 MB por processo (commit `18513a5`). A suíte completa de testes passou no GCP com a mudança.

Uma terceira rodada de 2 horas foi iniciada para medir o efeito e interrompida a pedido, com a última amostra no minuto 60. **Ela não mostra se o teto funciona em carga:** até ali o log de escrita por nó (679 a 734 MB, somando os dois processos) ficou praticamente igual ao da segunda rodada sem o teto (679 a 735 MB), porque o limite ainda não tinha sido atingido. A diferença só poderia aparecer depois desse ponto. O critério de disco continua reprovado.

## Defeitos achados antes da rodada

A revisão do conjunto, feita antes da carga, achou problemas que foram corrigidos com teste: critérios que aprovavam sem medir (disco e reassinatura), líder sem maioria que deixava o assinante sem avisos, usuário de um banco de dados que não conseguia assinar, cliente lento segurando o envio, conexões sem limite, e repetição de `DROP TTL` que não completava.

## O que continua experimental

- Partição por tempo, TTL (Time To Live, o prazo de validade do registro) e `LIVE SELECT` pelo gateway só com `AXON_GATEWAY_EXPERIMENTAL=true`.
- `LIVE SELECT` apenas em um shard, com a chave do shard no filtro.
- Movimentação de slots recusada quando há tabela que expira.
- Limites conhecidos, sem correção:
  - a recusa de movimentação vale também com a chave desligada;
  - há corridas de microssegundos entre assinar e a conexão com o nó cair;
  - `kill` com identificador errado encerra a assinatura;
  - um `DEFINE TTL` durante uma movimentação de slots não é barrado;
  - repetir um `DEFINE PARTITION` que falhou em parte é recusado se o shard que falhou já recebeu registros;
  - repetir um `DROP PARTITION ... AT` que falhou em parte para no primeiro shard que já não tem a partição.
- Não foi testado: mais de 200 escritas por segundo, mais de 100 assinantes, rodada maior que 2 horas, religar o nó derrubado, falha de rede entre nós.
