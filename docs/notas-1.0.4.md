# Notas da versão 1.0.4

A 1.0.4 corrige defeitos achados na [1.0.3](notas-1.0.3.md): pontos em que o motor aceitava e ignorava um comando, falhava em silêncio ou liberava o que devia negar. Recomendada para quem usa `PERMISSIONS` ou Data Rules. A lista item a item está em [defeitos-1.0.4.md](defeitos-1.0.4.md).

**O formato de armazenamento mudou** para as ligações entre registros. Faça um backup antes de atualizar.

## Segurança

| Defeito até a 1.0.3 | Na 1.0.4 |
|---|---|
| Um caminho cujo primeiro campo faltava lia o campo de mesmo nome do próprio registro, e uma regra como `dono.equipe = 'a'` liberava registros sem `dono` | O caminho dá nulo |
| Uma condição que comparava tipos incompatíveis com `<` ou `>` era sempre verdadeira | A comparação é falsa, e portanto a forma negada, como `NOT (nivel > 3)`, passa a ser verdadeira |

**Antes de atualizar:** revise as políticas que dependem de caminhos ou de comparações entre tipos diferentes. Com ligações de verdade, `dono.equipe = 'a'` passa a liberar quando o registro ligado atende, e uma regra com negação (`dono.bloqueado != true`) pode passar a negar. Quem pode escrever o campo de ligação passa a influenciar essas regras.

## Mudanças de comportamento

| Quem é afetado | Na 1.0.3 | Na 1.0.4 |
|---|---|---|
| Quem grava `cliente:ana` em um campo | Guardava um texto | Guarda uma ligação: navegação, `FETCH` e travessias funcionam, e `type::is::string` é falso |
| Quem declara um tipo que não existe, como `array<string>` | Era aceito sem validar | Erro |
| Quem grava texto em coluna `decimal` ou `uuid` | Era aceito | Texto numérico é convertido em `decimal`; valor inválido é recusado |
| Quem converte com `<tipo>` | Convertia o nome do campo ou mantinha o texto | Converte o valor ou dá erro |
| Quem usa `ADD CONSTRAINT`, `FOREIGN KEY` de tabela, `INSERT` sem lista de colunas ou `RETURN` de diferença, campo ou expressão | Era ignorado ou fazia outra coisa | Erro |
| Quem repete `DEFINE FIELD` sobre coluna `NOT NULL` | A restrição sumia | Erro (revise scripts de migração reexecutados) |
| Quem muda o tipo de uma coluna com dados que não cabem | Era aceito | Erro; para converter, passe antes por `any` |
| Quem remove uma coluna | Os valores continuavam gravados | Os valores são apagados |
| Quem consulta uma tabela inexistente | A tabela era criada | Nada é criado; `ALTER` em tabela inexistente é erro |
| Quem usa uma variável não definida | Valia nulo | Erro (`??` e `?:` continuam aceitando) |
| Quem usa intervalos (`1..10`) | Davam nulo | `a..b` exclui o fim e `a..=b` inclui |
| Quem usa `ONLY` | Era ignorado em parte dos comandos | Devolve o objeto e dá erro se houver mais de um registro |
| Quem usa apelido de tabela | Dependia do caminho cair no próprio registro | `apelido.campo` é sempre campo da tabela |
| Quem remove coluna citada em `PERMISSIONS`, Data Rule, `CHECK`, `ASSERT` de outra coluna ou evento | Era aceito | Erro que diz onde a coluna é usada. A procura é por nome e pode recusar além do necessário |
| Quem escreve programas AxonPL com ligações | O campo era texto | A ligação vale como o texto em comparações, `in`, chaves e métodos de texto, mas `type` continua dizendo `record` |
| Quem restaura uma exportação com tipos que não existem, como `json` ou `array<string>` | Era aceito | O comando de definição é recusado: ajuste o tipo no arquivo antes de importar |

Também passam a funcionar `ORDER BY` por apelido, o operador `?:`, `IN` e `CONTAINS` com intervalo e `SELECT ... FROM type::record(tabela, chave)`. `START` e `LIMIT` negativos dão erro claro, e funções de texto, número, lista, objeto, tipo, tempo e criptografia conferem a quantidade de argumentos.

## Dados gravados antes

- Uma ligação gravada pela 1.0.3 continua sendo texto: comparações, ordenação e agrupamento a tratam como igual à ligação, mas navegação, `FETCH` e políticas só a seguem depois que o campo for gravado de novo.
- Valores antigos que não cabem no tipo da coluna continuam como estão.
- Em tabela com `SHARD BY` sobre um campo de ligação, registros antigos e novos podem cair em partições diferentes (lido no código, não testado).

## Base em arquivo

A base em arquivo (`FileBackend`) agora reabre quando há valores vazios ou binários, inclusive um arquivo da 1.0.3 com valor vazio.

## Voltar para a 1.0.3

Não é um caminho suportado. A 1.0.3 lê algumas ligações gravadas pela 1.0.4 como objeto `{"$record": [...]}` e não lê os valores binários da base em arquivo. Para voltar, restaure o backup feito antes da atualização.

## O que continua aberto

- Com `GROUP BY`, um campo não agrupado no `SELECT` ainda vem de um registro qualquer.
- `SELECT * FROM` uma tabela de arestas continua devolvendo lista vazia.
- Funções de geografia, vetor, chave e valor, grafo, busca e registro ainda não conferem a quantidade de argumentos.
- `UPSERT` com `WHERE` continua criando o registro quando ele não existe, como documentado.
- `CONTAINSANY`, `CONTAINSALL`, `CONTAINSNONE` e `NONEINSIDE` continuam sem ser aceitos na leitura do comando.
- Uma ligação guardada em variável ou parâmetro não casa com o texto equivalente em todos os operadores.
- As [limitações de segurança conhecidas](notas-1.0.0.md#limitações-de-segurança-conhecidas) continuam valendo.
