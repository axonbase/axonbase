# Notas da versão 1.0.5

A 1.0.5 corrige o que a [1.0.4](notas-1.0.4.md) respondia errado sem avisar. Recomendada para quem usa `JOIN`, consulta histórica, limite de tempo de consulta ou blocos com `RETURN`. O detalhe de cada item está em [defeitos-1.0.5.md](defeitos-1.0.5.md).

O formato dos registros não muda. Um banco de dados criado na 1.0.4 abre na 1.0.5.

**Antes de atualizar:** repita o `CREATE INDEX` dos índices sem `UNIQUE` depois da atualização, para que passem a ser usados.

## Mudanças de comportamento

| Quem é afetado | Na 1.0.4 | Na 1.0.5 |
|---|---|---|
| Quem usa `AT` ou `BEFORE` | Recebia o dado atual | Erro: o servidor não grava histórico |
| Quem usa `JOIN` | `WHERE` e `ORDER BY` falhavam em silêncio | Funcionam, assim como três tabelas, `GROUP BY` e `LEFT JOIN`. Coluna sem prefixo, `RIGHT`, `FULL` e `FETCH` em junção são recusados |
| Quem usa `RETURN` dentro de bloco | O bloco continuava e gravava | O `RETURN` encerra o bloco |
| Quem trata `query timeout excedido` como "nada foi gravado" | O erro podia vir com registros gravados | Erro antes de gravar não grava nada. Com a gravação em curso, o servidor espera e responde o resultado |
| Quem cancela pela atividade um comando de esquema, usuário, SAGA ou partição | Podia interromper no meio | Só cancela antes de começar |
| Quem cria índice antes da primeira linha, sem `CREATE TABLE` ou `DEFINE TABLE` | Era aceito | Erro |
| Quem repete o nome de um índice ou evento com outra definição | Substituía em silêncio | Erro (`DEFINE` continua redefinindo) |
| Quem usa `DROP EVENT` ou `DROP INDEX` com nome presente em duas tabelas | Removia um deles | Erro: informe `ON tabela` |
| Quem consulta por número em coluna `float`, `number`, `decimal` ou `double` com índice `UNIQUE` | Usava o índice e podia não achar a linha | Varre a tabela |
| Quem escreve `TIMEOUT` no fim de um comando ou usa `LIVE SELECT` pelo `/sql` | Era aceito sem efeito | Erro |

## Outras correções

- O índice sem `UNIQUE` passa a ser usado em igualdade e o `UNIQUE` atende parâmetros. O índice sem opção aparece como `COLUMNAR`, e a escrita passa a manter uma entrada por linha (custo não medido).
- `ERROR` pode abrir um bloco de `IF`, e o `SAVEPOINT` continua disponível depois do `ROLLBACK TO`.
- `EXPLAIN ANALYZE` mostra a parada antecipada do `LIMIT`.
- `DROP INDEX` em tabela grande ficou várias vezes mais rápido numa medição local.

## Limites que continuam

- Escrita enviada a outro servidor por `DATABASE LINK` ou `http` não é desfeita no estouro de prazo.
- Um `INSERT` interrompido em tabela nova pode deixar a tabela definida, sem linhas.
- `SELECT * FROM` uma tabela de arestas continua devolvendo lista vazia.
- Consulta ao vivo não avisa quando um registro deixa de atender ao `WHERE`.
- As [limitações de segurança conhecidas](notas-1.0.0.md#limitações-de-segurança-conhecidas) continuam valendo.

## Desenvolvimento

A compilação do módulo comum caiu de mais de dez minutos para segundos, e há três níveis de teste em [testes.md](testes.md).
