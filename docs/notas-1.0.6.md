# Notas da versão 1.0.6

A 1.0.6 corrige o teste de conexão das ferramentas. O DataGrip, o DBeaver e os pools de conexão verificam a conexão com `SELECT 1` ou `SELECT 'keep alive'`, e a [1.0.5](notas-1.0.5.md) recusava esses comandos com "SELECT esperava FROM".

O formato dos registros não muda. Um banco de dados criado na 1.0.5 abre na 1.0.6.

## Mudanças de comportamento

| Quem é afetado | Na 1.0.5 | Na 1.0.6 |
|---|---|---|
| Quem usa `SELECT` sem `FROM`, por exemplo `SELECT 1`, `SELECT 'keep alive'`, `SELECT 1 AS um` ou `SELECT NOW()` | Erro: "SELECT esperava FROM" | Devolve uma linha com o valor. Só vale quando todos os campos são constantes, parâmetros ou funções |
| Quem escreve `SELECT nome` e esquece o `FROM` | Erro | Continua sendo erro |

## Quem usava o contorno

Quem trocou a consulta de keep-alive do DataGrip por `RETURN 1` pode manter assim. `RETURN 1` continua funcionando.

## Limites que continuam

- `AT` e `BEFORE` continuam retornando erro: o servidor não grava histórico das versões dos registros.
- Os demais limites da [1.0.5](notas-1.0.5.md#limites-que-continuam) continuam valendo.
