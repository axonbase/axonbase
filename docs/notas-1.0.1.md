# Notas da versão 1.0.1

A 1.0.1 corrige estes problemas da 1.0.0:

- caminhos em que a condição de leitura de `PERMISSIONS` não era aplicada [na 1.0.0](notas-1.0.0.md#limitações-de-segurança-conhecidas): a leitura por id, o `FETCH`, a leitura de um registro ligado, o `LIVE SELECT` e o `JOIN`;
- uma falha de escrita que não constava nas notas da 1.0.0: `UPDATE`, `UPSERT` e `DELETE` [sobre uma variável](#escrita-sobre-uma-variável) ignoravam as `PERMISSIONS`;
- outra falha de escrita fora daquelas notas: [`RELATE` e `UNRELATE`](#arestas-relate-e-unrelate) ignoravam as `PERMISSIONS` da tabela da aresta;
- outros [contornos de permissão](#outros-contornos-fechados): um `CHECK` de quem grava, a exclusão de um registro, a exportação e a leitura de propriedades de aresta;
- resultados errados ou incompletos em consultas e escritas que usam [índice `COLUMNAR`](#índice-columnar).

**As correções de permissões mudam o resultado de comandos que funcionavam.** Leia as [mudanças de comportamento](#mudanças-de-comportamento) antes de atualizar. O formato gravado em disco não muda, e nenhum índice precisa ser reconstruído para os resultados voltarem a ficar certos.

## Escrita sobre uma variável

Na 1.0.0, quando o alvo da escrita era uma variável que guarda um record id (`LET $x = t:2; UPDATE $x SET dono = 'eu'`), o motor não encontrava a tabela do registro. Com isso:

- as condições `FOR update` e `FOR delete` não eram aplicadas, e quem tinha papel de escrita podia alterar, apagar ou tomar para si qualquer registro cujo id conhecesse;
- as definições de campo não eram aplicadas no `UPDATE`: tipo, `DEFAULT`, `ASSERT` e o cálculo de embeddings.

As Data Rules já valiam nesse caminho. A variável pode vir de um `LET` ou das variáveis enviadas na requisição.

**Confira os dados.** A atualização não revê o que foi gravado antes dela. Se `PERMISSIONS` ou `ASSERT` protegem uma tabela que usuários com papel de escrita alcançam, procure registros alterados indevidamente ou fora das definições de campo. A auditoria, quando ligada, mostra quem gravou.

## Arestas: RELATE e UNRELATE

Na 1.0.0, quem tinha papel de escrita criava e apagava arestas mesmo que a tabela da aresta negasse. Quando uma condição de leitura percorria o grafo, bastava criar a aresta para ler o registro negado. Agora as `PERMISSIONS` da tabela da aresta valem:

| Comando | Condição conferida | Quando ela nega |
|---|---|---|
| `RELATE` que cria uma aresta | `FOR create`, sobre o que seria gravado | O comando falha com `permission denied` |
| `RELATE` sobre uma aresta que já existe | `FOR update`, sobre a aresta como está | O comando falha com `permission denied` |
| `UNRELATE` | `FOR delete`, sobre cada aresta | A aresta fica e não aparece na resposta, sem erro |

A condição enxerga `in` (o registro de onde a seta sai), `out` (o registro aonde ela chega) e as propriedades da aresta. Para que cada usuário só crie arestas a partir de si: `DEFINE TABLE segue SCHEMALESS PERMISSIONS FOR create WHERE in = $auth.id`.

O `RELATE` também passa a recusar o caractere `|` no tipo da aresta, no nome das tabelas e no id dos registros ligados. O motor usa esse caractere para separar as partes da chave da aresta, e um id como `doc:'a|visivel'` criava uma aresta que era lida como sendo da tabela `visivel`, contornando as `PERMISSIONS` dela. Uma aresta com `|` já era lida errado em pelo menos um dos sentidos.

**Confira as arestas gravadas.** A atualização não apaga nem revê arestas criadas antes dela, inclusive as que contornem uma permissão. Revise as arestas das tabelas que suas condições de leitura percorrem.

## Outros contornos fechados

| Na 1.0.0 | O que acontece agora |
|---|---|
| Quem gravava criava uma tabela com um `CHECK` que lia um registro negado, e descobria o valor pelas recusas | O `CHECK` lê ligações com as permissões de quem grava, como o `ASSERT`. Se um dos dois ler uma ligação ou uma propriedade de aresta negada, a escrita é recusada |
| Apagar um registro com `\|` no id podia apagar a aresta de outro registro, mesmo com `FOR delete` negado | A exclusão só leva arestas do próprio registro |
| `GET /export` entregava todos os registros a qualquer usuário autenticado, sem aplicar `PERMISSIONS` | Exige administrador do banco, como o `/import`. O `axon export` precisa de uma credencial de administrador |
| `->aresta.campo` devolvia propriedades de uma aresta com `FOR select` negado | O `FOR select` da tabela da aresta vale para as propriedades. A ligação e os ids continuam visíveis |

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

### Quem usa RELATE e UNRELATE

- **Só muda para tabelas de aresta que declaram `FOR create`, `FOR update` ou `FOR delete`** (inclusive com `PERMISSIONS NONE`, que nega os três), e para comandos com `|`.
- **A condição vale para todas as sessões**, como nas demais escritas, inclusive root e o modo embutido. Uma condição com `$auth` ou `$token` nega a sessão que não tem esse dado.
- **Apagar um registro continua removendo as arestas dele,** mesmo que `FOR delete` da tabela da aresta negue. Quem controla isso é a permissão de apagar o registro.
- **O `CANCEL SAGA` continua desfazendo um `RELATE`** sem passar por essas condições.
- **Um `|` num id ou tipo de aresta, aceito antes, agora é erro.** Isso vale mesmo em bancos sem `PERMISSIONS`. Uma importação que contenha uma aresta assim é recusada.
- **Um banco com uma aresta antiga com `|` não pode ser exportado.** Já era assim na 1.0.0, com erro 500. A mensagem mostra a chave da aresta: remova-a com `UNRELATE` e exporte de novo.

### Quem é afetado pelas leituras

- **A condição vale para todas as sessões**, inclusive root, administradores, o modo embutido e o servidor sem autenticação. O `SELECT` já era assim. Uma condição que use `$auth` ou `$token` nega a sessão que não tem esse dado. Procure rotinas administrativas que leiam por id uma tabela com `PERMISSIONS`.
- **Uma escrita não copia o que a leitura nega.** Em `UPDATE meu:1 SET copia = t:2.campo`, a cópia fica nula se `t:2` for negado a quem grava.
- **`DEFAULT`, `ASSERT`, `CHECK` e condições de evento** que leiam um registro ligado passam a vê-lo com as permissões de quem grava. Um `ASSERT` ou `CHECK` que leia um registro ou uma propriedade de aresta negada a quem grava recusa a escrita, mesmo que a condição seja uma negação. Isso vale também para root e o modo embutido quando a condição de leitura os nega. Uma subconsulta dentro da restrição é diferente: ela enxerga só as linhas que quem grava pode ler, inclusive em `FROM $parent.campo`, e uma condição negada sobre o resultado pode aceitar a escrita. Revise as restrições que leem outras tabelas.
- **As próprias regras de acesso não mudam.** Ao avaliar `PERMISSIONS` e Data Rules, a ligação continua lendo o registro como ele é, inclusive nas subconsultas dentro de `PERMISSIONS`. Isso permite uma condição como `->pertence->equipe.nome = 'a'` mesmo que o usuário não possa ler a tabela `equipe`.
- **Num caminho `->aresta.campo`, um registro negado conta como registro sem o campo.** Se a aresta tiver uma propriedade com o mesmo nome, é ela que aparece.
- **As Data Rules continuam como estavam.** Numa tabela com `PERMISSIONS` e Data Rule, o registro precisa passar pelas duas, e a máscara continua aplicada.

### Quem exporta

- **Uma rotina de cópia que use `GET /export` com um usuário `viewer` ou `operator` passa a receber 403.** Use um administrador do banco. A rota `/admin/v1/backups/export` não mudou.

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

### Durante a atualização de um cluster

Na troca um nó de cada vez, as correções só valem nos nós já atualizados: uma consulta segue as regras do nó que a atende, e uma escrita, as do líder. Conte com as proteções novas depois que o último nó for trocado.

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
- O `RELATE` e o `UNRELATE` numa tabela de aresta com `PERMISSIONS` leem a aresta e avaliam a condição antes de gravar. Esse custo não foi medido.

## Índice COLUMNAR

Afeta quem tem algum índice `COLUMNAR`. Todos estes defeitos já existiam na 1.0.0.

| Defeito na 1.0.0 | Exemplo | O que acontece agora |
|---|---|---|
| A igualdade devolvia vazio ou parte das linhas para alguns valores, e falhava com erro para alguns textos longos | `WHERE v = 57755` | A consulta devolve o mesmo que a varredura da tabela |
| Numa coluna com números e textos numéricos misturados, a igualdade só achava o tipo escrito na consulta | `WHERE v = 10` não achava a linha gravada com `'10'` quando outra tinha `10` | As duas são achadas, como na varredura |
| Um índice em construção já atendia consultas, com as linhas indexadas até ali | Com 200.000 linhas, um `count()` que devia dar 20.000 deu 4.952, 9.401 e 14.152 | O índice só atende quando fica pronto. Até lá a consulta varre a tabela |
| Redefinir um índice deixava consultas simultâneas usarem o antigo enquanto ele era apagado | `DEFINE INDEX` repetido sobre o mesmo índice | O antigo deixa de atender antes de perder entradas |
| Com nome acentuado no namespace, no banco, na tabela, na coluna ou no índice, as escritas e a igualdade falhavam com `BufferOverflowException` | `` DEFINE INDEX p_col ON TABLE `preço` COLUMNS `número` COLUMNAR `` | Funciona como com os demais nomes. As chaves de quem não usa acento não mudam |

Nos três primeiros casos, `UPDATE` e `DELETE` com o mesmo `WHERE` também deixavam linhas de fora, e um `UPSERT` podia criar um registro novo em vez de alterar o existente. A contagem de linhas das estatísticas de tabela, na API (Application Programming Interface) de administração, também vinha parcial durante a construção.

### Confira os dados gravados

A atualização não refaz escritas antigas. Se um `UPDATE`, `UPSERT` ou `DELETE` com `WHERE coluna = valor` rodou sobre uma coluna com índice `COLUMNAR`, procure linhas que deviam ter mudado ou saído e continuam como estavam, e registros repetidos criados por `UPSERT`. Nenhuma linha fora da condição foi alterada ou apagada, porque o `WHERE` sempre foi conferido em cada registro.

### É preciso reconstruir o índice?

- **Índice criado na 0.7.0 ou depois: não.** As entradas já guardam a linha e o valor, e o formato não muda.
- **Índice criado antes da 0.7.0 e nunca recriado: recomendado.** As entradas não guardam o valor. A igualdade passa a ler a tabela, com o resultado certo e mais devagar. Para o índice voltar a ser usado, apague e crie de novo, com `DROP INDEX nome ON TABLE tabela` seguido do `DEFINE INDEX ... COLUMNAR` original. Enquanto a construção roda, as consultas varrem a tabela. Na dúvida sobre a versão em que o índice foi criado, recriar é seguro.
- **Índice com nome acentuado:** se a tabela já tiver registros, apague e crie de novo, por segurança. A 1.0.0 não conseguia gravar entradas nele.

### Desempenho

A igualdade passa a ler o conteúdo das entradas do índice, e carrega só os registros que podem ter o valor. A 1.0.0 procurava o registro de toda entrada com o mesmo começo de chave, mesmo de outro valor. Numa comparação com um número, o motor também percorre as entradas de texto da mesma coluna; numa coluna só de números não há nenhuma. Nada disso foi medido.

### O que continua errado

| Limitação | Quando acontece | O que fazer |
|---|---|---|
| **Duas linhas podem receber a mesma chave no índice, e uma apaga a entrada da outra.** O `count()` e outros agregados respondidos pelo índice contam uma linha a menos, e a igualdade pode deixá-la de fora | Exige ids de texto e uma coincidência entre o fim de um valor e o começo do id. Foi reproduzido com os ids `c:sales` e `c:ales` e dois textos de 150 e 151 caracteres que diferem só no último | Não use índice `COLUMNAR` em tabela com ids de texto escolhidos por quem grava, se a contagem precisar ser exata. Recriar o índice não resolve |

A correção definitiva muda o formato da chave e exige reconstruir os índices. Ficou para uma versão futura. E, por leitura do código, sem reprodução: uma consulta que já estava em andamento quando o índice começa a ser redefinido ou apagado pode terminar com resultado parcial.

## O que continua sem proteção

> **A 1.0.1 não torna `PERMISSIONS` uma fronteira de isolamento completa.** Os casos abaixo foram reproduzidos nesta versão do código e já existiam na 1.0.0. Não constavam nas notas dela.

| Limitação | Exemplo | O que fazer |
|---|---|---|
| A resposta de uma escrita traz o registro inteiro quando a permissão de escrita autoriza, mesmo que a de leitura negue | `UPDATE t:1 SET marca = 1` | Dê permissão de escrita só sobre registros que o usuário também pode ler |
| `/admin/v1/backups/export` leva todos os registros, sem `PERMISSIONS` nem Data Rules, a um operador de escopo root | Cópia lógica do servidor | Trate essa credencial como a de um administrador |
| A conferência do `RELATE` não é atômica com a gravação (lido no código, não reproduzido) | Dois `RELATE` simultâneos sobre uma aresta nova podem passar pela `FOR create` e o segundo alterar a aresta do primeiro | Não dependa só de `FOR update` quando houver escritas concorrentes na mesma aresta |
| **Uma tabela de aresta sem `PERMISSIONS` de escrita continua aberta a quem grava.** Se uma condição de leitura percorre o grafo, criar a aresta libera a leitura do registro negado | Com `FOR select WHERE ->visivel->grupo.nome = 'aberto'` em `doc` e nada declarado em `visivel`, basta `RELATE doc:1->visivel->grupo:aberto` | Declare `FOR create`, `FOR update` e `FOR delete` em toda tabela de aresta usada numa condição de leitura |
| `RELATE` e `UNRELATE` não aplicam Data Rules nem conferem se quem grava pode ler os registros ligados | Um usuário com Data Rule liga um registro que a regra esconde dele | Use `PERMISSIONS` na tabela da aresta para limitar as pontas. Um `viewer` não grava arestas |
| A travessia (`->`), `graph::connected`, `graph::path` e a resposta do `UNRELATE` mostram os ids e as ligações de registros que o usuário não pode ler. Os campos não vêm | `RETURN graph::path(pessoa:ana, pessoa:cai)` | Não ponha dado sigiloso no id do registro nem trate a existência da ligação como segredo |

Continuam valendo também as [outras limitações de segurança da 1.0.0](notas-1.0.0.md#limitações-de-segurança-conhecidas), entre elas as de `SHOW SAGA TRANSACTION`, `CANCEL SAGA`, `REEMBED`, `DATABASE LINK` e consultas `banco.tabela`. E, por leitura do código, sem reprodução nesta versão: se uma conexão WebSocket se autentica de novo com uma identidade de outro banco, as assinaturas de `LIVE SELECT` já abertas continuam ligadas ao banco anterior.

## Validação

Tudo em máquinas Linux descartáveis no GCP:

- Os testes dos quatro caminhos (`ReadPermissionTest` e `LiveReadPermissionTest`) foram rodados sobre o código da 1.0.0: 33 dos 37 falham. Os outros 4 guardam comportamento que não podia mudar. Com a correção, os 37 passam.
- Os testes da escrita por variável (`VariableWriteTargetTest`) foram rodados sem a correção: 14 dos 15 falham, e o outro confere que quem pode gravar continua gravando.
- Os testes do `JOIN` (`JoinPermissionTest`) foram rodados sem a correção: 11 dos 13 falham, e os outros 2 guardam o que não podia mudar nas condições que usam `JOIN`.
- Os testes do índice `COLUMNAR` e de `graph::trail` (`ColumnarKeyEqualityTest`, `ColumnarBuildingIndexTest`, `ColumnarRedefineIndexTest`, `TableStatsBuildingIndexTest` e `GraphPermissionTest`) foram rodados sobre o código da 1.0.0: 14 dos 15 falham, e o outro confere que o índice pronto atende com o resultado certo. Com a correção, os 15 passam.
- O roteiro que reproduziu os problemas na imagem publicada foi repetido contra uma imagem construída com a correção: `graph::trail` devolveu só os ids e as arestas, a igualdade acertou os 2.804 valores (45 erravam na 1.0.0) e o `count()` deu 20.000 nas 40 leituras feitas a partir da criação do índice.
- Os testes de `RELATE` e `UNRELATE` (`RelatePermissionTest`) foram rodados sem a correção: 9 dos 12 falham, e os outros 3 guardam o que não podia mudar. Um décimo terceiro, da aresta forjada com `|`, falha mesmo com as `PERMISSIONS` aplicadas enquanto o caractere é aceito, e uma sondagem confirmou que a leitura era liberada. Com a correção, os 13 passam.
- Os testes do índice `COLUMNAR` com nomes acentuados (`ColumnarAccentedNameTest`) foram rodados sem a correção: os 4 falham com `BufferOverflowException`. Com ela, os 4 passam.
- Duas revisões independentes do diff desde a 1.0.0 apontaram os [outros contornos](#outros-contornos-fechados) e falhas nas primeiras correções deles. Os testes (`CheckEdgeLeakTest` e `ExportAuthorizationHttpTest`) falharam antes de cada correção. Uma terceira revisão, só das últimas correções, não achou nada que impedisse a publicação.

Sobre o código publicado, com o número 1.0.1:

- A suíte completa do motor passou: 3.111 testes, 19 pulados, nenhuma falha.
- As suítes dos oito SDKs (Software Development Kits) passaram contra um servidor sem autenticação, e os manifestos conferem. Contra um servidor com autenticação, numa execução anterior às últimas correções, sete passaram e dois testes de integração do Java falharam no login, limitação [já descrita na 1.0.0](notas-1.0.0.md).
- A atualização de um cluster de três nós desde a 1.0.0, um nó de cada vez e com escrita contínua, passou em 10 de 10 rodadas sem escrita perdida. Os três nós rodaram na mesma máquina.
- Um volume gravado pela imagem publicada da 1.0.0 foi aberto pela versão nova, em um nó: os índices colunares responderam certo sem reconstrução, o índice com nome acentuado passou a gravar, as arestas antigas continuaram, o `RELATE` negado pela tabela da aresta passou a ser recusado, e a exportação, a importação num banco novo e o reinício conferiram.
- O ponta a ponta do AxonBase Enterprise 0.10.0, na execução oficial, passou: restauração a um instante com 8 verificações, backup em cluster com 13 e restauração física com 4, nenhuma falha.

Ainda não foram verificados nesta versão: o cluster em máquinas separadas e o custo do `LIVE SELECT`.
