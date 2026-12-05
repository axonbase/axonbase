# Testes do motor

## Níveis

| Comando | O que roda | Quando usar |
|---|---|---|
| `scripts/testar.sh foco` | classes de teste tocadas e testes rápidos dos módulos alterados | enquanto se escreve o código |
| `scripts/testar.sh rapido` | tudo que não tem `@Tag("lento")` | antes de cada commit |
| `scripts/testar.sh completo` | o mesmo que `mvn test` | quando não houver máquinas na nuvem |
| `scripts/suite-gcp.sh` | tudo, dividido em quatro máquinas | antes de publicar |

Argumentos extras vão para o Maven, por exemplo `scripts/testar.sh rapido -o`.

O nível `foco` compara com o ponto em que o branch saiu de `main`. Para comparar com outra revisão, use `BASE=HEAD scripts/testar.sh foco`. Se o `pom.xml` da raiz mudou, ele roda o nível `rapido`. Com `-am`, o Maven também testa os módulos dos quais o módulo alterado depende. Mudanças fora do código Java não disparam teste.

## Rápidos e lentos

Uma classe recebe `@Tag("lento")` quando sobe nós de cluster ou passa de 5 s. A marca vai na classe, nunca em um método: as duas execuções gravam um relatório por classe, e marcar métodos faria uma sobrescrever a outra.

`mvn test` roda primeiro as classes sem a marca, em até 4 processos (`-Dtestes.forks=N` muda o número), e depois as lentas, uma de cada vez. Se houver falha na primeira parte de um módulo, o Maven para antes das lentas; para ver todas as falhas, use `-Dmaven.test.failure.ignore=true` e leia os relatórios.

Testes que rodam em paralelo usam `@TempDir` e não fixam pastas nem portas.

## Comandos das aulas

`ComandosDasAulasTest` executa os comandos de demonstração dos treinamentos 02 e 03 sobre o RocksDB e compara cada resposta com a esperada, em `axonbase-core/src/test/resources/aulas`. Ids gerados, instantes atuais e tempos medidos são normalizados. `INFO FOR ROOT` lista as funções, então a resposta esperada muda quando entra uma função nova.

Depois de uma mudança intencional, regrave e revise o diff:

```
mvn test -pl axonbase-core -am -Dtest=ComandosDasAulasTest -Daulas.gravar=true
```

## Suíte no GCP

O GCP (Google Cloud Platform) roda a suíte em quatro máquinas descartáveis `c2d-standard-8`. Quando a cota global de CPU do projeto não comporta as quatro, o roteiro usa `c2d-standard-4`.

```
PROJECT=<projeto> scripts/suite-gcp.sh
```

Se a imagem `axon-bench-base` estiver em outro projeto, informe `IMAGE_PROJECT=<projeto da imagem>`.

O roteiro:

- cria somente recursos com o prefixo `axon-bench`: a rede própria, a regra de SSH (Secure Shell) restrita ao IP (Internet Protocol) de quem roda e as máquinas;
- cria as máquinas sem conta de serviço, com prazo máximo e término por exclusão, e as apaga ao final, mesmo em caso de erro;
- mantém a rede e a regra de SSH para a próxima execução;
- envia apenas o que está commitado;
- divide as classes pelos tempos de `scripts/testes-pesos.tsv`;
- termina com erro se um teste falhar, se o Maven falhar ou se alguma classe de teste não tiver rodado;
- grava resumo, logs e relatórios em `target/suite-gcp/`.

O custo estimado considera o preço por hora de `PRECO_HORA` (US$ 0,3632) multiplicado pelo tempo de cada máquina, sem disco nem rede.

## Tempos medidos

Medidos num Mac de 12 núcleos e 32 GB com outros processos pesados rodando (carga média entre 25 e 200). Em máquina livre os valores devem ser menores.

| Medição | Tempo |
|---|---|
| compilação do `axonbase-common` | 9 s (antes, mais de 10 min) |
| `mvn test` em série, antes das mudanças (384 classes, 3226 testes) | 54 min 15 s |
| nível `rapido` com 1 processo | 3 min 41 s |
| nível `rapido` com 4 processos | 2 min 55 s a 3 min 22 s |

A suíte no GCP ainda não foi executada, portanto não há tempo nem custo medidos para ela.

## Falhas conhecidas

Na medição em série, com a máquina carregada, falharam quatro testes:

| Teste | Sintoma |
|---|---|
| `ClusterReplicationTest.concurrentWritesGroupAndConverge` | o líder perdeu a liderança durante as escritas |
| `ClusterElectionUnderLoadTest.aBlockedLogWriterDoesNotStopTheHeartbeats` | o líder perdeu a liderança durante as escritas |
| `LeadershipTransferClusterTest.transfersUnderLoadAreInvisible` | a liderança terminou em outro nó |
| `DrainHttpTest.operationsApi` | porta já em uso (corrigido: a porta agora sai de uma faixa abaixo da efêmera) |

As quatro classes foram repetidas três vezes isoladas, sem falha. Isso aponta para a carga da máquina nas três de cluster, mas falta confirmar numa máquina dedicada.
