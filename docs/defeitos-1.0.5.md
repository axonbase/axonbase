# Defeitos a corrigir na 1.0.5

Observados na 1.0.4 durante a produção do treinamento 03. Os comandos e as respostas reais estão em `axonbase-academy/videos/03-axonql-avancado/saidas/defeitos-suspeitos.md`.

Regra geral: **nada pode ser aceito e ignorado, nem falhar em silêncio**. Quando o motor não implementa algo, recusa com erro claro. As recusas novas não valem na releitura do catálogo, então um banco de dados criado na 1.0.4 continua abrindo.

## Gravidade alta

1. **Consulta histórica devolvia o dado atual.**

   **Recusada.** `AT` e `BEFORE` dão erro em `SELECT`, `EXPLAIN`, `LIVE SELECT` e subconsulta. O servidor abre só os armazenamentos `memory` e RocksDB, que não gravam histórico. O histórico do `WalBackend` (usado apenas por quem embute o motor) não guarda exclusões nem sobrevive a reinício, então também é recusado.

2. **`JOIN` com condição sobre a tabela juntada devolvia vazio.** **Corrigido:** o `WHERE` vale sobre a linha já juntada.

3. **`JOIN` ignorava `ORDER BY`.** **Corrigido**, inclusive com `LIMIT`, `START` e apelido de coluna.

4. **`JOIN` da tabela com ela mesma misturava colunas.** **Corrigido** com apelidos distintos. Sem apelidos, é recusado.

5. **`JOIN` não casava ligação com `id`.** **Corrigido:** o `ON` usa a mesma igualdade do `WHERE` (ligação casa com o texto dela, número casa com texto numérico).

6. **Outros casos silenciosos de `JOIN`.**
   - Lados do `ON` invertidos, três ou mais tabelas, `GROUP BY` e `GROUP ALL`: **corrigidos**.
   - `LEFT [OUTER] JOIN`: **implementado**. `INNER JOIN` é o mesmo que `JOIN`.
   - `RIGHT JOIN` e `FULL JOIN`: **recusados**.
   - Coluna sem prefixo de tabela, tabela desconhecida e `FETCH` numa junção: **recusados**.
   - `ON` que não ligue a tabela juntada a uma anterior: **recusado**.

7. **`RETURN` dentro de bloco não interrompia.** **Corrigido:** encerra o bloco e os blocos de `IF` que o contêm. Um bloco usado como valor (`LET $x = { RETURN 2 }`) encerra só a si mesmo. Um `RETURN` solto num script continua sem encerrar o script.

## Gravidade média

8. **Índice sem `UNIQUE` não era usado.** **Corrigido para índices criados a partir da 1.0.5.** O índice sem opção passa a manter as mesmas entradas do `COLUMNAR`, é gravado como `COLUMNAR` (aparece assim em `INFO`, `DESCRIBE` e na exportação) e atende igualdade. Ele não responde agregações, para o resultado não mudar em relação à varredura.
   - Índice criado na 1.0.4 continua sem entradas: repita o mesmo `CREATE INDEX` para construí-las.
   - Depois de exportar e importar, o índice vira um `COLUMNAR` comum, que também atende agregações.
   - A escrita na tabela passa a manter uma entrada por linha. O custo não foi medido.

9. **Índice `UNIQUE` não era usado com parâmetro.** **Corrigido** para parâmetro e literal à esquerda.
   - Para número ou texto numérico com parâmetro ou literal à esquerda, a tabela é varrida. A exceção é o texto numérico em coluna declarada como texto.
   - Com literal à direita numa coluna `float`, `number`, `decimal` ou `double`, a tabela é varrida. Numa coluna `int`, o índice só atende um inteiro escrito sem casas decimais. Isso muda o plano em relação à 1.0.4, que podia esconder a linha.
   - **Não mudado:** `IN` de um item e `UNIQUE` de duas colunas continuam varrendo.
   - **Pendente:** `coluna = 1` (literal à direita) num `UNIQUE` sem tipo declarado continua sem alcançar outro registro que guarde o texto `'1.0'`, como na 1.0.4.
   - O índice deixou de ser consultado quando a origem não é a tabela inteira (`FROM t:1 WHERE ...`).

10. **`CREATE INDEX` aceitava nome repetido, tabela e coluna inexistentes.** **Recusado.**
    - A tabela precisa estar definida ou ter registros. Criar índice antes da primeira linha agora exige `CREATE TABLE` ou `DEFINE TABLE`.
    - A coluna só é recusada quando a tabela declara colunas com esquema e nenhum registro a tem.
    - Repetir a mesma definição continua aceito. O mesmo nome em tabelas diferentes continua aceito.
    - `DEFINE INDEX` continua redefinindo.

11. **`EXPLAIN ANALYZE` não refletia a parada do `LIMIT`.** **Corrigido** para a varredura que para cedo.

12. **Bloco que começa com `ERROR` não era aceito.** **Corrigido**, com e sem chaves depois de `THEN` e `ELSE`.

13. **Cláusula `TIMEOUT` não existe.** **Recusada** quando a palavra encerra o comando (antes virava apelido da tabela). `TIMEOUT 5s` já dava erro. A cláusula não foi implementada; o limite continua sendo `AXON_QUERY_TIMEOUT`.

14. **`DROP EVENT` não dizia a tabela.** **Corrigido:** aceita `ON [TABLE] tabela`. Sem a tabela, um nome presente em duas tabelas é recusado, e o mesmo vale para `DROP INDEX`. `CREATE EVENT` com nome existente e outra definição é recusado; `DEFINE EVENT` continua substituindo.

15. **`SELECT` em tabela de arestas devolve vazio.** **Não mudado.** As arestas são guardadas fora da tabela e lidas por travessia (`->tipo->`). O treinamento 03 (aula 1.3) já ensina esse comportamento. Recusar a consulta depende de decisão do dono, porque a mesma tabela também pode ter registros comuns.

16. **`SAVEPOINT` sumia depois do `ROLLBACK TO`.** **Corrigido:** o ponto continua disponível, como no padrão SQL (Structured Query Language).

17. **Escrita respondia "query timeout excedido" e ficava gravada.** **Corrigido** no `/sql`, no `/rpc` e no WebSocket. Antes de cada gravação o motor confere o prazo, num passo que exclui a desistência de quem espera a resposta:
    - Prazo estourado antes de gravar: responde o erro de sempre e nada é gravado.
    - Prazo estourado durante a gravação: o servidor espera o fim dela e responde o resultado, mesmo depois do prazo.
    - Script em que um comando já foi gravado e o seguinte foi interrompido: responde que parte do script já tinha sido aplicada.
    - Gravação que não termina em mais um prazo (no mínimo 30 s): responde desfecho desconhecido (`OUTCOME_UNKNOWN`).
    - Comandos que gravam em vários passos (esquema, usuários, SAGA, `PARTITION`) só podem ser cancelados antes de começar. Isso vale também para o cancelamento manual pela atividade.
    - Escrita abandonada dentro de uma transação aberta (WebSocket): a transação não pode mais ser confirmada.
    - O armazenamento `memory` passa a gravar cada comando de escrita em um lote só, como o RocksDB.
    - **Limites:** a escrita enviada a outro servidor por `DATABASE LINK` ou `http` não é desfeita. A definição automática de uma tabela nova por um `INSERT` interrompido pode permanecer, sem linhas. `REEMBED` e programas AxonPL gravam por partes e respondem como script. A rota interna de shards continua respondendo desfecho desconhecido para escrita.

18. **`DROP INDEX` demorava e podia ficar pela metade no prazo.** A causa principal era uma gravação no log para cada entrada apagada. Agora são lotes de 10 mil: em 300 mil linhas e um índice `COLUMNAR`, no RocksDB local, o comando passou de 14 a 21 s para 5 a 7 s, em máquina carregada (também vale para as outras limpezas de índice). Criar e apagar o mesmo índice várias vezes seguidas deixa o `DROP INDEX` mais lento (6 s, 10 s e 19 s em três rodadas).
    - Uma vez iniciado, o `DROP INDEX` termina, e a resposta é o resultado dele.
    - Se o processo cair no meio, o reinício reconstrói o índice.
    - **Não mudado:** as chaves ainda são lidas e apagadas uma a uma, e o comando segura as escritas do banco de dados enquanto roda. Remover por faixa seria o próximo passo.

## Achados da revisão antes da publicação

1. `UNIQUE` em coluna numérica escondia a linha (`10` gravado como `10.0`), e `UPDATE` e `DELETE` respondiam sucesso sem efeito. **Corrigido** (item 9). O índice sem `UNIQUE` já devolvia o mesmo que a varredura nesses tipos e agora tem teste.
2. `JOIN` com variável, lista ou subconsulta como origem era recusado. **Voltou a ser aceito**, com apelido ou, para variável, pelo nome dela.
3. Repetir o `CREATE INDEX` simples reconstruía o índice. **Corrigido:** com a mesma definição e o índice pronto, nada é feito.
4. Falha sem mensagem no `/sql` não gerava resposta de erro. **Corrigido:** responde `ERR` com o tipo da falha.
5. `ORDER BY` e `HAVING` pelo nome implícito do agregado (`count`) eram recusados em junção. **Corrigido**.
6. O teste `semDepuracaoOPrazoContinuaValendo`, do AxonPL (a linguagem procedural do AxonBase), falhava em máquina rápida porque o limite de passos chegava antes do prazo. **Corrigido no teste**, que agora deixa só o prazo capaz de interromper. O motor não mudou.

## Menores

| Item | O que foi feito |
|---|---|
| `FETCH naoexiste` ignorado | Recusado quando a lista de campos não tem o nome, ou quando a tabela com esquema não o declara nem o tem. Com `SELECT *` em tabela sem esquema continua aceito |
| `graph::path` com sentido inválido | Recusado |
| `LIVE SELECT` pelo `/sql` | Recusado, com indicação do WebSocket (`/rpc/ws`) |
| Consulta ao vivo não avisa quem sai do `WHERE` | Não mudado |
| Leitura fantasma em transação | Não mudado: limite documentado em `docs/escala-e-durabilidade.md` |
| Mensagem de conflito com caracteres nulos | Corrigida: a chave sai separada por `/` |
| Transação aberta depois de `COMMIT` com conflito | Não mudado |
| `DROP INDEX` lento com 300 mil linhas | Corrigido em parte (veja o item 18) |
| `DELETE` lento com 300 mil linhas | Não investigado |
