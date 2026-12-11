# Notas da versão 1.1.2

A 1.1.2 corrige três defeitos do motor e refaz as integrações do kit para Python com o LangChain e o Agno. O formato dos registros não muda: um banco de dados criado na 1.1.1 abre na 1.1.2.

## O que foi corrigido no motor

- `->aresta[WHERE ...]` passa a filtrar a travessia. Antes a condição era ignorada e a resposta trazia todos os destinos. O filtro não enxerga arestas que o `FOR select` esconde.
- A busca vetorial com `WHERE`, `PERMISSIONS` ou regras de dados devolve os registros que passam no filtro. Antes devolvia só os que estivessem entre os candidatos do índice HNSW (Hierarchical Navigable Small World, a busca aproximada de vizinhos), às vezes nenhum.
- `REMOVE TABLE` apaga o que todos os índices guardavam, e não só o geográfico. Uma tabela recriada com o mesmo nome de índice vinha sem resultados na busca vetorial, e um índice colunar ainda somava os valores removidos.

## Kit para Python

- `axonbase.langchain.AxonBaseVectorStore` e `axonbase.agno.AxonBaseVectorDb`, síncronos e assíncronos. Sem um gerador de embeddings na aplicação, o banco de dados gera os vetores.
- `axonbase.store.AxonBaseStore`, para usar o mesmo armazenamento sem biblioteca nenhuma.
- O cliente WebSocket reconecta uma única vez, já autenticado, quando várias chamadas perdem a conexão.

Exemplos no [README do kit](../axonbase-sdk-python/README.md).

## Mudanças de comportamento

| Quem é afetado | Na 1.1.1 | Na 1.1.2 |
|---|---|---|
| Consulta com `->aresta[WHERE ...]` | Condição ignorada | Condição aplicada, com menos destinos |
| Busca vetorial com filtro que poucos registros atendem | Resposta incompleta, rápida | Resposta completa, com leitura da tabela inteira |
| Adaptadores antigos do kit para Python | Mínimo `langchain-core` 0.2 e `agno` 1.0 | Mínimo `langchain-core` 1.0 e `agno` 3.0 |

## Atenção, quem usou o adaptador LangChain da 1.1.1

Ao gravar sem identificadores, ele reutilizava `0`, `1` e assim por diante a cada lote, sobrescrevendo documentos. Esses documentos precisam ser carregados de novo.

## Limites que continuam

- `SELECT * FROM` numa tabela de arestas continua vazio, porque a aresta não é um registro. A consulta é feita pela travessia.
- Os demais limites da [1.1.0](notas-1.1.0.md) continuam valendo.
