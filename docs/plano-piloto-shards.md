# Plano do piloto experimental: shards com tempo, assinatura ao vivo e pagamentos

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Provar, em carga pequena, que um app de entregas funciona com pedidos em shards que expiram por tempo, rastreamento ao vivo e pagamento gravado junto com o pedido.

**Architecture:** Três mudanças no gateway, todas desligadas por padrão: aceitar partição por tempo e TTL (Time To Live, o prazo de validade do registro) em tabela dividida, oferecer `LIVE SELECT` por WebSocket limitado a um shard, e manter pedido e pagamento no mesmo shard pela mesma chave. O motor de armazenamento não muda.

**Tech Stack:** Java 21, Maven, JUnit 5, Jetty, AxonQL, GCP (Google Cloud Platform) para a carga.

**Spec:** [shards.md](shards.md), [particoes-e-camada-fria.md](particoes-e-camada-fria.md), [plano-escala-e0-e5.md](plano-escala-e0-e5.md)

## Global Constraints

- O recurso é **experimental** e não vai para uso real. Ele só liga com `AXON_GATEWAY_EXPERIMENTAL=true`; sem a variável, o gateway recusa o mesmo que recusa hoje.
- Mensagens novas saem em `pt-BR` e `en` (`ShardMessages`).
- Fora do escopo: fila de eventos, análises pesadas, camada fria, `JOIN`, busca textual, `PERMISSIONS` em tabela dividida e mudança no formato gravado.
- Testes unitários e de integração podem rodar na máquina local. Carga só no GCP, projeto `inovatta-513812`, apenas em recursos com prefixo `axon-bench`, com a imagem base em `projeto-pessoal-274816`.
- Commits sem linha de coautoria.

## Review Focus

1. Troca de líder com assinatura aberta: o cliente precisa ser desconectado para assinar de novo, nunca ficar mudo.
2. `DEFINE PARTITION` que grava em um shard e falha no outro: o erro diz quais receberam, e repetir o comando conclui.
3. Movimentação de slots com tabela que expira: precisa ser recusada antes de copiar qualquer registro.
4. `LIVE SELECT` sem a chave de shard no `WHERE`: recusado, nunca assinado só em parte dos shards.
5. Pagamento e pedido com chaves que caem em shards diferentes: o bloco inteiro é recusado e nada é gravado.

## Arquivos

| Arquivo | Responsabilidade |
|---|---|
| `axonbase-core/.../shard/ShardGateway.java` | Opção `experimental`, roteamento de partição e TTL, escolha do shard da assinatura |
| `axonbase-core/.../shard/DdlPlanner.java` | Permitir partição e TTL em tabela dividida |
| `axonbase-core/.../shard/ShardMover.java` | Recusar movimentação quando há tabela que expira |
| `axonbase-core/.../shard/ShardMessages.java` | Textos das recusas novas |
| `axonbase-server/.../GatewayMain.java` | Ler `AXON_GATEWAY_EXPERIMENTAL` |
| `axonbase-server/.../GatewayServer.java` | Registrar `/rpc` quando experimental |
| `axonbase-server/.../GatewayLiveEndpoint.java` (novo) | WebSocket do gateway: repasse das notificações de um shard |
| `axonbase-server/src/test/.../PilotGatewayTest.java` (novo) | Testes de integração das tarefas 1 a 5 |
| `axonbase-server/src/test/.../PilotLoad.java` (novo) | Gerador da carga pequena e conferência |
| `scripts/pilot-gates/run.sh` (novo) | Sobe nós, gateway e carga nas máquinas do GCP |

Comando de teste das tarefas 1 a 5:

```bash
mvn -pl axonbase-server -am test -Dtest=PilotGatewayTest -Dsurefire.failIfNoSpecifiedTests=false
```

Os testes usam o mesmo arranjo do `ShardGatewayHttpTest`: servidores em memória e o gateway iniciado por `GatewayMain.start`. Se a partição não funcionar em memória, os shards do teste passam a usar disco em `@TempDir`.

---

### Task 1: Chave do recurso experimental

**Files:**
- Modify: `axonbase-core/.../shard/ShardGateway.java` (record `Options`)
- Modify: `axonbase-server/.../GatewayMain.java`
- Test: `axonbase-server/src/test/java/com/axonbase/server/PilotGatewayTest.java`

**Interfaces:**
- Produces: `ShardGateway.Options(Duration mapTtl, boolean checkExplicitIds, boolean experimental)`, `Options withExperimental(boolean on)`, padrão `false`; `GatewayContext` expõe `boolean experimental()`.

- [ ] **Step 1: Escrever o teste** `semAChaveParticaoContinuaRecusada`: com `pedido SHARD BY cliente_id`, `DEFINE PARTITION ON TABLE pedido FIELD quando INTERVAL 5m` responde 400 com `REFUSED`.
- [ ] **Step 2: Rodar e ver passar** (é o comportamento de hoje; o teste protege o padrão).
- [ ] **Step 3: Implementar** a opção e a leitura de `AXON_GATEWAY_EXPERIMENTAL` (só o valor `true` liga).
- [ ] **Step 4: Rodar** `PilotGatewayTest` e `ShardGatewayHttpTest`: os dois verdes.
- [ ] **Step 5: Commit** `feat: chave experimental do gateway`

### Task 2: Partição por tempo e TTL em tabela dividida

**Files:**
- Modify: `axonbase-core/.../shard/ShardGateway.java` (caso `Statement.Partition` de `plan`)
- Modify: `axonbase-core/.../shard/DdlPlanner.java` (`checkOtherDefinitions`, `isDefinition`)
- Modify: `axonbase-core/.../shard/ShardMessages.java`
- Test: `PilotGatewayTest.java`

**Interfaces:**
- Consumes: `GatewayContext.experimental()`.
- Produces: com a chave ligada, `DEFINE PARTITION`, `DEFINE TTL`, `DROP PARTITION` e `DROP TTL` de tabela dividida vão a **todos** os shards, como os demais comandos de definição. Recusas novas: `sharded_cold` (`COLD AFTER` e `ALTER PARTITION ... TO COLD|HOT`) e `sharded_show_partitions`.

- [ ] **Step 1: Escrever os testes**
  - `particaoChegaATodosOsShards`: após definir pelo gateway, `SHOW PARTITIONS ON TABLE pedido` direto em cada shard, depois de 40 `CREATE` com clientes distintos, devolve pelo menos uma partição em cada um.
  - `ttlRemoveEmTodosOsShards`: `DEFINE TTL ON TABLE posicao FIELD quando AFTER 1s`, 40 registros, e `SELECT count() FROM posicao GROUP ALL` chega a 0 em até 90 s.
  - `dividirTabelaQueJaExpiraContinuaRecusado`: definir a partição antes e depois o `SHARD BY` responde `REFUSED`, porque a regra ficaria só no shard base. A ordem aceita é `SHARD BY` primeiro.
  - `camadaFriaRecusada`: `COLD AFTER 1d` responde `REFUSED`.
  - `indiceUnicoContinuaExigindoAChave`: `UNIQUE` sem `cliente_id` responde `REFUSED`.
  - `falhaParcialInformaQuemRecebeu`: com um shard parado, o erro é `PARTIAL_WRITE`; religado o shard, repetir o comando conclui.
- [ ] **Step 2: Rodar e ver falhar** com `sharded_partition`.
- [ ] **Step 3: Implementar.** Como `replicate` do `ShardMover` copia as definições do shard base, confirmar que partição e TTL vêm em `ShardRequest.DEFINITIONS`.
- [ ] **Step 4: Rodar** os testes: verdes.
- [ ] **Step 5: Commit** `feat: particao e TTL em tabela dividida (experimental)`

### Task 3: Movimentação de slots recusada para tabela que expira

A cópia compara origem e destino registro a registro. Com expiração rodando, a comparação falha no meio da movimentação, então o piloto usa número fixo de shards.

**Files:**
- Modify: `axonbase-core/.../shard/ShardMover.java` (`move`)
- Test: `PilotGatewayTest.java`

**Interfaces:**
- Produces: recusa `move_expiring_table` quando as definições do shard base têm `DEFINE PARTITION` ou `DEFINE TTL` de uma tabela dividida.

- [ ] **Step 1: Escrever o teste** `movimentacaoComTabelaQueExpiraERecusada`: `POST /admin/shard/move` responde `REFUSED`, a época do mapa não muda e `count()` continua 40.
- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar** a conferência antes de `startMigration`.
- [ ] **Step 4: Rodar** `PilotGatewayTest` e `ShardGatewayHttpTest`: verdes.
- [ ] **Step 5: Commit** `feat: recusa mover slots de tabela que expira`

### Task 4: Pagamento no mesmo shard do pedido

Não pede código novo: `BEGIN` e `COMMIT` já valem quando todo o bloco cai no mesmo shard. A tarefa prova isso e documenta o desenho.

```sql
DEFINE TABLE pedido SHARD BY cliente_id;
DEFINE TABLE pagamento SHARD BY cliente_id;
DEFINE INDEX pagamento_idem ON TABLE pagamento COLUMNS cliente_id, chave UNIQUE;

BEGIN;
CREATE pedido SET cliente_id = 'c1', numero = 'p1', total = 50, status = 'PAGO';
CREATE pagamento SET cliente_id = 'c1', pedido = 'p1', valor = 50, chave = 'abc';
COMMIT;
```

**Files:**
- Test: `PilotGatewayTest.java`
- Modify: `docs/shards.md` (subseção "Pagamento junto com o pedido", com o exemplo acima)

- [ ] **Step 1: Escrever os testes**
  - `pedidoEPagamentoSaoAtomicos`: o bloco grava os dois.
  - `falhaNoPagamentoDesfazOPedido`: repetir a `chave` `'abc'` com o pedido `p2` falha e o pedido `p2` não existe.
  - `blocoEmShardsDiferentesERecusado`: dois `cliente_id` de shards distintos respondem `REFUSED` e nada é gravado.
- [ ] **Step 2: Rodar.** Se algum falhar, parar e investigar antes de mudar o desenho.
- [ ] **Step 3: Documentar** em `docs/shards.md`.
- [ ] **Step 4: Commit** `test: pagamento e pedido no mesmo shard`

### Task 5: `LIVE SELECT` pelo gateway, em um shard

O cliente rastreia um pedido ou os pedidos de um cliente, então a chave de shard sempre é conhecida. Assinar um único shard evita juntar fluxos de vários.

**Files:**
- Create: `axonbase-server/.../GatewayLiveEndpoint.java`
- Modify: `axonbase-server/.../GatewayServer.java` (`listen`)
- Modify: `axonbase-core/.../shard/ShardGateway.java`, `ShardMessages.java`
- Test: `PilotGatewayTest.java`

**Interfaces:**
- Produces: `public ShardInfo ShardGateway.liveShard(GatewaySession session, Statement.Live live)`. Tabela dividida exige `campo_de_shard = valor` no `WHERE` (recusa `live_key_required`); tabela sem `SHARD BY` vai ao shard base; durante movimentação, recusa.
- Produces: `/rpc` no gateway, só com a chave ligada. Aceita `signin`, `authenticate`, `use`, `query` (apenas um `LIVE SELECT`) e `kill`. Os demais métodos respondem erro.
- Consumes: o `/rpc` do nó (`WsRpcServlet`) e a descoberta de líder que o `GroupShardClient` usa.

Regras do repasse: o gateway abre um WebSocket com o líder do shard, repete nele a autenticação e o `use` do cliente, e encaminha as notificações sem alterar. Se essa conexão cair **ou o líder mudar** (conferir a cada 1 s), fecha a conexão do cliente com o código 1012, e o cliente assina de novo. Aviso emitido entre a queda e a nova assinatura se perde: o cliente relê o registro depois de assinar.

- [ ] **Step 1: Conferir a premissa** com um teste `soOLiderEmiteAvisos` em um shard Raft de três nós: assinar nos três e gravar uma vez. Esperado: um aviso, só no líder. Se os seguidores também emitirem, ajustar a regra de repasse antes de seguir.
- [ ] **Step 2: Escrever os testes**
  - `assinaturaRecebeCriacaoEAtualizacao`: `LIVE SELECT * FROM pedido WHERE cliente_id = 'c1'` recebe `CREATE` e `UPDATE` de `c1`.
  - `assinaturaNaoRecebeOutroCliente`: gravação de `c2` não gera aviso.
  - `semChaveERecusado`: sem `WHERE`, resposta com `REFUSED`.
  - `killEncerra`: depois de `kill`, nenhuma notificação chega.
  - `trocaDeLiderDesconectaOCliente`: parar o líder fecha a conexão com 1012 em até 10 s; a nova assinatura volta a receber.
  - `semAChaveExperimentalRpcNaoExiste`: a conexão em `/rpc` falha.
- [ ] **Step 3: Rodar e ver falhar** (hoje o gateway não tem `/rpc`).
- [ ] **Step 4: Implementar** `liveShard` e o endpoint.
- [ ] **Step 5: Rodar** `PilotGatewayTest`, `ShardGatewayHttpTest` e `ShardRouteSecurityTest`: verdes.
- [ ] **Step 6: Commit** `feat: LIVE SELECT pelo gateway em um shard (experimental)`

### Task 6: Carga pequena no GCP

O objetivo é ver o recurso funcionar, não medir capacidade.

**Files:**
- Create: `axonbase-server/src/test/java/com/axonbase/server/PilotLoad.java`
- Create: `scripts/pilot-gates/run.sh` (empacota como `scripts/shard-gates/run.sh`)
- Create: `docs/piloto-shards-resultado.md`

**Ambiente:** 4 máquinas `axon-bench-*`: três com um nó do shard `s0` e um do shard `s1` cada (dois grupos Raft de três nós, em portas diferentes) e uma com o gateway e o gerador.

**Carga, por 1 hora:**

| Item | Valor |
|---|---|
| Escritas | 200 por segundo: 20% pedido com pagamento, 80% posição |
| Partição de `pedido` e `pagamento` | `INTERVAL 5m RETENTION 15m` |
| TTL de `posicao` | `AFTER 10m` |
| Assinaturas abertas | 100 |
| Falhas provocadas | derrubar o líder de `s0` aos 20 min e o de `s1` aos 40 min |

**Critérios de aprovação:**

- [ ] Nenhuma escrita confirmada se perde antes do prazo de expiração.
- [ ] Nenhum pedido sem pagamento, nem pagamento sem pedido.
- [ ] Fora das janelas de falha, 100% dos avisos chegam, com p99 (o tempo que 99% deles não ultrapassam) abaixo de 1 s.
- [ ] Após cada queda, clientes assinam de novo e voltam a receber em até 10 s.
- [ ] Registros vencidos somem em até 2 minutos após o prazo, e o disco estabiliza depois de 30 minutos.
- [ ] Tempo da primeira escrita após cada troca de líder registrado no resultado (medir, sem meta: há a conferência de chave primária).

- [ ] **Step 1: Escrever** `PilotLoad` com os subcomandos `run` (gera carga e grava cada confirmação em arquivo) e `check` (confere os critérios e sai com 1 se reprovar).
- [ ] **Step 2: Ensaiar** localmente por 1 minuto com o gerador apontado para o arranjo do teste, só para validar o gerador.
- [ ] **Step 3: Rodar no GCP**, guardar a saída e apagar as máquinas.
- [ ] **Step 4: Escrever** `docs/piloto-shards-resultado.md` com cada critério aprovado ou reprovado, e o que continua experimental.
- [ ] **Step 5: Commit** `test: carga pequena do piloto de shards`
