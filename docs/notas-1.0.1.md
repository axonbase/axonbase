# Notas da versão 1.0.1 (rascunho)

A 1.0.1 corrige quatro caminhos em que a condição de leitura de `PERMISSIONS` não era aplicada na [1.0.0](notas-1.0.0.md#limitações-de-segurança-conhecidas): a leitura por id, o `FETCH`, a leitura de um registro ligado e o `LIVE SELECT`. Corrige também uma falha de escrita que não constava nas notas da 1.0.0: `UPDATE`, `UPSERT` e `DELETE` sobre uma variável ignoravam as `PERMISSIONS`.

**Estas correções mudam o resultado de comandos que funcionavam.** Leia as [mudanças de comportamento](#mudanças-de-comportamento) antes de atualizar. O formato gravado em disco não muda.

## Escrita sobre uma variável

Na 1.0.0, quando o alvo da escrita era uma variável que guarda um record id (`LET $x = t:2; UPDATE $x SET dono = 'eu'`), o motor não encontrava a tabela do registro. Com isso:

- as condições `FOR update` e `FOR delete` não eram aplicadas, e quem tinha papel de escrita podia alterar, apagar ou tomar para si qualquer registro cujo id conhecesse;
- as definições de campo não eram aplicadas no `UPDATE`: tipo, `DEFAULT`, `ASSERT` e o cálculo de embeddings.

As Data Rules já valiam nesse caminho. A variável pode vir de um `LET` ou das variáveis enviadas na requisição.

**Confira os dados.** A atualização não revê o que foi gravado antes dela. Se `PERMISSIONS` ou `ASSERT` protegem uma tabela que usuários com papel de escrita alcançam, procure registros alterados indevidamente ou fora das definições de campo. A auditoria, quando ligada, mostra quem gravou.

## Leitura

Em todos os casos abaixo, vale a mesma condição `FOR select` que o `SELECT` sobre a tabela já aplicava.

| Caminho | Exemplo | O que acontece agora com um registro negado |
|---|---|---|
| Leitura por id | `RETURN t:1.campo`, `LET $x = t:1; RETURN $x.campo` | O campo vem nulo, como num registro que não existe |
| `FROM` com ids que não nomeiam a tabela | `SELECT * FROM $id`, `SELECT * FROM [t:1, t:2]` | O registro fica fora do resultado |
| `FETCH` | `SELECT ->comprou->t AS itens FROM c:1 FETCH itens` | O record id continua no lugar, sem os campos |
| Registro ligado | `RETURN c:1->comprou->t.campo`, ou o mesmo caminho num `WHERE` | O valor fica de fora, e o filtro não o enxerga |
| `JOIN` | `SELECT * FROM pai JOIN t ON pai.k = t.k` | O registro fica fora da junção, e a linha que dependia dele não aparece. A falha não constava nas notas da 1.0.0 |
| Funções de grafo | `graph::trail(c:1, t:2)` | A linha do nó traz só o `id` e as arestas do caminho |
| `LIVE SELECT` | qualquer assinatura numa tabela com `PERMISSIONS` | O aviso não é enviado |

No `LIVE SELECT`, um `$parâmetro` do filtro ou das colunas passa a vir de quem assinou. Antes vinha das variáveis de quem gravava.

## Mudanças de comportamento

### Quem escreve por variável

- **Um registro negado fica como está**, e o comando devolve uma lista vazia, sem erro. Um `UPSERT` sobre o id escrito por extenso continua devolvendo `permission denied`.
- **Um `UPDATE` que gravava valores fora das definições de campo passa a falhar**, e os campos com `DEFAULT` que estavam ausentes passam a ser preenchidos.

### Quem é afetado pelas leituras

- **A condição vale para todas as sessões**, inclusive root, administradores, o modo embutido e o servidor sem autenticação. O `SELECT` já era assim. Uma condição que use `$auth` ou `$token` nega a sessão que não tem esse dado. Procure rotinas administrativas que leiam por id uma tabela com `PERMISSIONS`.
- **Uma escrita não copia o que a leitura nega.** Em `UPDATE meu:1 SET copia = t:2.campo`, a cópia fica nula se `t:2` for negado a quem grava.
- **`DEFAULT`, `ASSERT` e condições de evento** que leiam um registro ligado passam a vê-lo com as permissões de quem grava. Um `ASSERT` que dependia de um registro que o usuário não pode ler passa a recusar a escrita.
- **As próprias regras não mudam.** Ao avaliar `PERMISSIONS`, Data Rules e `CHECK`, a ligação continua lendo o registro como ele é, inclusive nas subconsultas dentro de `PERMISSIONS`. Isso permite uma condição como `->pertence->equipe.nome = 'a'` mesmo que o usuário não possa ler a tabela `equipe`.
- **Num caminho `->aresta.campo`, um registro negado conta como registro sem o campo.** Se a aresta tiver uma propriedade com o mesmo nome, é ela que aparece.
- **As Data Rules continuam como estavam.** Numa tabela com `PERMISSIONS` e Data Rule, o registro precisa passar pelas duas, e a máscara continua aplicada.

### Quem usa LIVE SELECT

- **O aviso segue o estado do registro na hora da escrita.** Um registro que deixa de ser visível não gera aviso nenhum, nem avisa o assinante de que ele perdeu o acesso. Um cliente que mantém uma cópia local precisa reconsultar de tempos em tempos.
- **No `DELETE`, a condição é avaliada depois da remoção.** Se ela depender de arestas que o `DELETE` remove junto com o registro, o aviso não é entregue.
- **Com `DIFF`,** quando o assinante não podia ler o estado anterior, a diferença é calculada a partir de um registro vazio: só chegam operações `add`.
- **As variáveis são as da hora da assinatura.** Um `LET` feito depois não altera a assinatura. Para mudar o filtro, encerre com `KILL` e assine de novo.
- **Quem assinou autenticado para de receber avisos** quando a conexão deixa de estar autenticada, por exemplo com `invalidate`. Isso vale também para tabelas sem `PERMISSIONS`.
- **Uma condição de `PERMISSIONS` que falhe ou entre em recursão durante o aviso** nega o aviso, sem desfazer a escrita, e o motor registra o evento `live_query_permission_failed`.
- **O aviso é calculado sem trocar a identidade da conexão que grava.** Na 1.0.0, escritas simultâneas podiam fazer uma assinatura ser avaliada com a identidade de outro assinante.

### Quem usa o motor embutido

O registro `LiveBus.Subscription` ganhou os componentes `variables` e `authenticated`. Código que o construa ou desmonte precisa ser ajustado.

## Desempenho

**A leitura por id, o `FETCH` e a leitura de um registro ligado numa tabela com `PERMISSIONS` ficam mais lentos, porque agora avaliam a condição.** O custo passa a ser parecido com o de um `SELECT` por id, que já avaliava a condição na 1.0.0. Tabelas sem `PERMISSIONS` não tiveram diferença relevante.

Tempo por registro lido por id, em microssegundos, mediana de três rodadas alternando as duas versões numa máquina `n2-standard-8` do GCP (Google Cloud Platform), com uma thread, RocksDB, 2.000 registros por tabela e sem rede:

| Condição da tabela | Um id por comando, 1.0.0 | Um id por comando, 1.0.1 | 100 ids por comando, 1.0.0 | 100 ids por comando, 1.0.1 | `SELECT` por id, 1.0.1 |
|---|---|---|---|---|---|
| Sem `PERMISSIONS` | 9,3 | 8,6 | 5,3 | 5,3 | 5,0 |
| Comparação simples (`dono = $auth.id`) | 4,4 | 5,3 | 3,1 | 4,3 | 6,0 |
| Caminho no grafo (`->pertence->usuario.equipe = 'a'`) | 4,3 | 16,3 | 3,1 | 12,7 | 15,4 |
| Subconsulta sem `$` (`dono INSIDE (SELECT ...)`) | 4,4 | 15,9 | 3,1 | 4,1 | 16,3 |

- O custo depende da condição. Uma comparação simples acrescenta cerca de 1 microssegundo por registro. Uma condição que percorre o grafo é avaliada a cada registro, e um `FETCH` de muitos registros paga esse preço em cada um.
- O resultado de uma subconsulta sem `$` é reaproveitado dentro do mesmo comando, por isso o custo se dilui quando ele lê muitos registros.
- Uma consulta com um caminho como `$x.campo` ou `a.b` deixa de varrer a tabela em várias threads quando algum `FOR select` do banco usa subconsulta, travessia de grafo ou uma função que não seja de cálculo sobre os próprios valores.
- O `LIVE SELECT` avalia a condição uma vez por assinatura e por registro gravado (duas com `DIFF`), dentro do tempo da escrita. Esse custo não foi medido.
- O `JOIN` avalia a condição uma vez para cada registro da tabela ligada, antes de juntar. Esse custo não foi medido.

## O que continua sem proteção

> **A 1.0.1 não torna `PERMISSIONS` uma fronteira de isolamento completa.** Os casos abaixo foram reproduzidos nesta versão do código e já existiam na 1.0.0. Não constavam nas notas dela.

| Limitação | Exemplo | O que fazer |
|---|---|---|
| A resposta de uma escrita traz o registro inteiro quando a permissão de escrita autoriza, mesmo que a de leitura negue | `UPDATE t:1 SET marca = 1` | Dê permissão de escrita só sobre registros que o usuário também pode ler |

Continuam valendo também as [outras limitações de segurança da 1.0.0](notas-1.0.0.md#limitações-de-segurança-conhecidas), entre elas as de `SHOW SAGA TRANSACTION`, `CANCEL SAGA`, `REEMBED`, `DATABASE LINK` e consultas `banco.tabela`. E, por leitura do código, sem reprodução nesta versão: se uma conexão WebSocket se autentica de novo com uma identidade de outro banco, as assinaturas de `LIVE SELECT` já abertas continuam ligadas ao banco anterior.

## Validação

Tudo em máquinas Linux descartáveis no GCP:

- Os testes dos quatro caminhos (`ReadPermissionTest` e `LiveReadPermissionTest`) foram rodados sobre o código da 1.0.0: 33 dos 37 falham. Os outros 4 guardam comportamento que não podia mudar. Com a correção, os 37 passam.
- Os testes da escrita por variável (`VariableWriteTargetTest`) foram rodados sem a correção: 14 dos 15 falham, e o outro confere que quem pode gravar continua gravando.
- Os testes do `JOIN` (`JoinPermissionTest`) foram rodados sem a correção: 11 dos 13 falham, e os outros 2 guardam o que não podia mudar nas condições que usam `JOIN`.
- A suíte completa do motor passou com as correções de permissões: 3.062 testes, 19 pulados, nenhuma falha.

Ainda não foram verificados nesta versão: as suítes dos SDKs (Software Development Kits), o ponta a ponta do AxonBase Enterprise, a atualização desde a 1.0.0, o cluster em máquinas separadas e o custo do `LIVE SELECT`.
