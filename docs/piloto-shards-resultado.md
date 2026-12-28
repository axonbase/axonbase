# Resultado da carga pequena do piloto de shards

Rodada de 28/12/2026 no GCP (Google Cloud Platform), com o [plano do piloto](plano-piloto-shards.md) como referência. **12 critérios aprovados e 1 reprovado (disco).** O recurso continua experimental.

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

O critério compara o maior uso entre os minutos 45 e 60 com o maior uso entre os minutos 30 e 45, e reprova acima de 20% de crescimento. Valores em MB (megabytes) da pasta inteira do nó:

| Minuto | `n1` | `n2` | `n3` |
|---|---|---|---|
| 0 | 299 | 295 | 295 |
| 18 | 487 | 404 | 404 |
| 30 | 559 | 792 | 768 |
| 39 | 783 | 960 | 932 |
| 48 | 790 | 1.189 | 1.159 |
| 57 | 790 | 1.283 | 1.088 |

O `n1` perdeu os dois processos nas quedas, por isso parou de crescer e não serve de evidência.

O que se sabe:

- A pasta medida inclui os logs de texto dos processos, com uma linha por requisição: 131 MB no `n2` ao fim da rodada. Eles crescem sempre e não são dados do banco de dados.
- O log de replicação (Raft) é guardado por 30 minutos por padrão (`AXON_RAFT_RETAIN_MINUTES`). Somado à retenção de 15 minutos das partições, a janela de 30 a 60 minutos pode ter começado antes de o uso se estabilizar.
- O `n3` caiu de 1.159 para 1.088 MB no fim, o que indica limpeza em andamento. O `n2` ainda crescia.

O que não se sabe: quanto de cada parte (dados, log de replicação, logs de texto) explica o crescimento, porque a rodada mediu só o total e as VMs foram apagadas. **Vazamento de espaço não está descartado.** Para fechar o critério falta uma rodada mais longa, medindo cada pasta em separado.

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
- Não foi testado: mais de 200 escritas por segundo, mais de 100 assinantes, rodada maior que 1 hora, religar o nó derrubado, falha de rede entre nós.
