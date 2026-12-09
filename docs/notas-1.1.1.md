# Notas da versão 1.1.1

A 1.1.1 corrige o driver JDBC (Java Database Connectivity, a interface padrão de acesso a bancos de dados em Java). Com a [1.1.0](notas-1.1.0.md), o teste de conexão do DataGrip passava, mas a primeira consulta falhava com "method getType not supported by this driver". O servidor não muda: só o jar `axonbase-jdbc-1.1.1-all.jar` traz a correção.

O formato dos registros não muda. Um banco de dados criado na 1.1.0 abre na 1.1.1.

## O que foi corrigido

- O resultado de uma consulta agora informa o que as ferramentas perguntam antes de ler valores: tipo do cursor (`getType`), concorrência, sentido e tamanho do lote, avisos e o `Statement` de origem (`getStatement`).
- Leitura de valores em mais formas: `getShort`, `getByte`, `getFloat`, `getBigDecimal`, `getTimestamp`, `getDate`, `getTime`, `getBytes`, `getNString` e `getObject(coluna, Classe)`. Datas aceitam o tipo datetime do servidor ou texto ISO-8601 com fuso.
- `unwrap` e `isWrapperFor` funcionam no resultado. Nos demais objetos do driver, `unwrap` para um tipo que não se aplica passa a lançar `SQLException`, em vez de `ClassCastException`.
- Os métodos `executeLargeUpdate`, `executeLargeBatch`, `setLargeMaxRows` e `getLargeUpdateCount` funcionam. Antes lançavam `UnsupportedOperationException`.

## Quem é afetado

| Quem é afetado | Na 1.1.0 | Na 1.1.1 |
|---|---|---|
| DataGrip, DBeaver e outras ferramentas que abrem o resultado de uma consulta | Erro "method getType not supported by this driver" | Consulta abre normalmente |
| Quem lê colunas numéricas ou de data com o tipo declarado | Erro de método não suportado | Valor convertido |
| Quem chama `unwrap` com um tipo que o objeto não implementa | `ClassCastException` | `SQLException` |

## Limites que continuam

- O driver continua recusando, de propósito, a atualização pelo cursor (`updateXxx`), fluxos, LOB (Large Object, objeto grande), matrizes JDBC, `getURL` e cursor nomeado.
- O tipo das colunas continua sendo informado como `VARCHAR` nos metadados, e `SELECT 1` pode chegar como `1.0`.
- Os demais limites da [1.1.0](notas-1.1.0.md) continuam valendo.
