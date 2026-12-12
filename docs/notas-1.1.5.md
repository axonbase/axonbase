# Notas da versão 1.1.5

A 1.1.5 corrige a perda de gravações quando várias chamadas alteram o mesmo registro ao mesmo tempo num servidor único. O formato dos registros não muda. Atualize assim que puder.

## O que foi corrigido

- `UPDATE`, `UPSERT`, `DELETE`, `RELATE`, `UNRELATE`, `IF` e `CALL`, fora de uma transação, travam o que vão alterar antes de ler. Antes eles podiam responder sucesso e a gravação se perder, e `SET n = n - 1 WHERE n > 0` podia deixar vender além do estoque. O cluster já não tinha o problema.
- O conflito de versão e a leitura fantasma saem pelo WebSocket com o código `-32009`. Antes saíam como `-32003`, e o `ConflictError` dos SDKs (Software Development Kits) nunca era levantado.
- O driver JDBC (Java Database Connectivity) desfaz a transação quando o `commit` é recusado, e informa o conflito como `SQLTransactionRollbackException`, com SQLState `40001`. Antes a conexão ficava presa no erro.

## Mudança de comportamento

Escritas sobre os mesmos dados agora esperam umas pelas outras. O alcance da espera depende do comando:

| Comando | O que espera |
|---|---|
| `UPDATE` ou `DELETE` por identificador, em tabela sem índice, chave primária ou evento | só quem altera aquele registro |
| Os demais `UPDATE` e `DELETE` | quem altera a mesma tabela |
| `CALL`, `RELATE`, `UNRELATE`, comando com escrita por dentro, tabela com evento e `COMMIT` | quem altera o banco de dados |

Quem espera mais de 30 segundos recebe o erro `-32009` e pode repetir o comando. Uma procedure ou um evento demorado, por exemplo com chamada externa, segura as demais escritas do banco de dados enquanto roda.

## O que continua igual

Uma transação aberta com `BEGIN` não é repetida pelo servidor: quem a abriu recebe o conflito e repete.

```sql
UPDATE estoque:a SET quantidade = quantidade - 1 WHERE quantidade > 0;
```

O comando acima, sozinho, já é seguro. Para ler, decidir na aplicação e só depois gravar, use uma transação e repita no conflito.

`RETURN` e `LET` que leem uma chave com `kv::get` e gravam com `kv::set` continuam sem proteção: use uma transação.

## Limites que continuam

- `REEMBED` pode sobrescrever uma alteração feita no mesmo registro enquanto o gerador de embeddings responde.
- Um `CALL`, um `RELATE` ou um evento que grave por uma ligação apontada para o próprio banco de dados espera por si mesmo e falha após 30 segundos.
