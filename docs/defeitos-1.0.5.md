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
   - Para valor numérico (ou texto numérico) com parâmetro ou literal à esquerda, o `UNIQUE` só é usado quando a coluna declara o tipo do valor. Sem o tipo, a tabela é varrida.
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
| `DROP INDEX` e `DELETE` lentos com 300 mil linhas | Não investigado |
