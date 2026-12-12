# Notas da versão 1.1.5

A 1.1.5 corrige a perda de gravações quando várias chamadas alteram o mesmo registro ao mesmo tempo num servidor único. O formato dos registros não muda. Atualize assim que puder.

## O que foi corrigido

- `UPDATE`, `UPSERT`, `DELETE`, `RELATE`, `UNRELATE`, `IF` e `CALL`, fora de uma transação, passam a rodar cada um na própria transação, repetida quando outra escrita confirma antes. Antes eles podiam responder sucesso e a gravação se perder, e `SET n = n - 1 WHERE n > 0` podia deixar vender além do estoque. O cluster já se comportava assim.
- O conflito de versão e a leitura fantasma saem pelo WebSocket com o código `-32009`. Antes saíam como `-32003`, e o `ConflictError` dos SDKs (Software Development Kits) nunca era levantado.
- O driver JDBC (Java Database Connectivity) desfaz a transação quando o `commit` é recusado, e informa o conflito como `SQLTransactionRollbackException`, com SQLState `40001`. Antes a conexão ficava presa no erro.

## Mudança de comportamento

Um comando que altera vários registros e falha no meio agora não deixa nada gravado. Antes, em servidor único, os registros já alterados ficavam.

## O que continua igual

Uma transação aberta com `BEGIN` não é repetida pelo servidor: quem a abriu recebe o conflito e repete.

```sql
UPDATE estoque:a SET quantidade = quantidade - 1 WHERE quantidade > 0;
```

O comando acima, sozinho, já é seguro. Para ler, decidir na aplicação e só depois gravar, use uma transação e repita no conflito.
