# Notas da versão 1.0.2

A 1.0.2 fecha caminhos pelos quais uma credencial restrita fazia mais do que ler os próprios dados. Chamamos aqui de **sessão somente leitura** a de um papel `viewer` ou a de um pedido com o cabeçalho `Axon-Role-Cap: viewer`.

**As correções mudam o resultado de comandos que funcionavam.** Leia a tabela de mudanças de comportamento antes de atualizar. O formato gravado em disco não muda.

## Mudanças de comportamento

| Comando | Quem é afetado | Na 1.0.1 | Na 1.0.2 |
|---|---|---|---|
| Ler uma tabela, um banco de dados ou um namespace que não existe | Sessão somente leitura | O nome era criado | O resultado vem vazio e nada é criado |
| Consultar por um `DATABASE LINK` | Sessão somente leitura | O outro servidor respondia com a credencial da ligação | Recusado |
| `INFO FOR ROOT` | Identidade de escopo `NAMESPACE` ou `DATABASE`, com qualquer papel | Listava todos os usuários, namespaces e bancos de dados | Recusado |
| `INFO FOR NAMESPACE` | Identidade de escopo `DATABASE` | Listava os bancos de dados do namespace | Lista só o próprio |
| `LIVE SELECT` e `KILL`, também pelos métodos `live` e `kill` do RPC (Remote Procedure Call) | Sessão somente leitura | Aceitos | Recusados. Uma aplicação que acompanha dados em tempo real precisa de um usuário com outro papel, limitado por `PERMISSIONS` |
| `vector::embed`, `vector::fromstr` e `campo @@ 'texto'` | Sessão somente leitura | Sem limite | Ver os limites abaixo |
| `DEFINE EMBEDDING ... KEY ENV` | Todos | Aceitava o nome de qualquer variável do servidor | Nomes iniciados por `AXON_` são recusados |

Quem não tem papel `viewer` nem usa o teto continua criando a tabela ao citá-la e usando ligações, consultas ao vivo e embeddings como antes.

## Outros caminhos fechados

| Caminho | Na 1.0.1 | Na 1.0.2 |
|---|---|---|
| `Axon-Role-Cap` no WebSocket | O cabeçalho era ignorado: a conexão tinha o poder inteiro da credencial | O teto vale para a conexão inteira |
| Função `SECURITY DEFINER` chamada por quem só lê | Dentro dela, a sessão deixava de ser somente leitura | A restrição de quem chama continua valendo. A função ainda lê com a identidade do dono |
| `CANCEL` sem transação, ou de uma sessão somente leitura que nada gravou | Refazia o catálogo do servidor inteiro a partir do disco | Não faz nada além de encerrar a transação |
| `SELECT * FROM AUDIT_CASES` e `DESCRIBE SAGA` | Mostravam dados de qualquer banco de dados | Em sessão somente leitura, exigem identidade de escopo `ROOT` |
| `SHOW SAGA TRANSACTION` em sessão somente leitura | Criava o banco de dados `system/saga` quando ele não existia | Responde vazio |
| `kv::get` e `kv::scan` de uma chave vencida em sessão somente leitura | Apagavam a chave | A chave só deixa de aparecer |
| Depurar um programa com o teto `viewer` e um usuário sem papel | Aceito | Recusado |

O teto `Axon-Role-Cap` é escolhido por quem faz o pedido. Para entregar acesso somente de leitura a um programa ou a um agente, crie um usuário ou um token de serviço de um banco de dados com o papel `viewer`.

## Correção de leitura

`SELECT * FROM outro_banco.tabela:id`, sobre outro banco de dados do mesmo namespace, terminava em erro interno. Agora devolve o registro, com as mesmas regras de escopo e de leitura.

## Embeddings em sessão somente leitura

Cada chamada envia texto ao provedor de embeddings e pode gerar custo. Em sessão somente leitura:

| Limite | Padrão | Variável do servidor |
|---|---|---|
| O texto precisa estar escrito na consulta ou numa variável. Um campo do registro, uma subconsulta ou uma função são recusados | Sempre | |
| Textos diferentes por pedido (repetir o mesmo texto não conta) | 4 | `AXON_EMBEDDING_READ_MAX_CALLS` |
| Caracteres por texto | 8000 | `AXON_EMBEDDING_READ_MAX_CHARS` |
| Chamadas simultâneas, separadas das usadas por quem grava | 2 | `AXON_EMBEDDING_READ_CONCURRENCY` |

Uma variável pode guardar um valor lido antes no mesmo pedido: os limites de quantidade e de tamanho são o que contém esse caso.

Expressões do esquema e de `PERMISSIONS`, escritas pelo administrador, não têm esses limites. Quando as vagas estão ocupadas, a consulta espera até o `TIMEOUT` do embedding e então é recusada.

## Chave do embedding

O valor da variável citada em `KEY ENV` é enviado à URL (Uniform Resource Locator) do embedding, escolhida por quem o define. Por isso um administrador de um banco de dados conseguia receber variáveis do servidor, entre elas a senha do usuário raiz.

- Nomes iniciados por `AXON_` são recusados, em qualquer combinação de maiúsculas e minúsculas.
- `AXON_EMBEDDING_ALLOWED_ENV`, uma lista separada por vírgulas, restringe os nomes aceitos. **Recomendamos defini-la:** sem ela, outras variáveis do ambiente do servidor continuam disponíveis.
- Uma definição gravada antes com um nome recusado não impede o servidor de subir nem a importação de um dump. O erro aparece quando o embedding é usado, inclusive numa escrita que calcula o vetor.

**Antes de atualizar:** se algum embedding usa uma chave em variável iniciada por `AXON_`, renomeie a variável e redefina o embedding.

**Se um administrador de banco de dados não é de confiança,** considere trocar a senha do usuário raiz e os segredos do ambiente do servidor, e confira as URLs mostradas por `INFO FOR DATABASE`.

## Durante a atualização de um cluster

Na troca um nó de cada vez, as correções só valem nos nós já atualizados. Conte com as proteções novas depois que o último nó for trocado.

## O que continua sem proteção

> **A 1.0.2 não torna `PERMISSIONS` uma fronteira de isolamento completa.**

Uma identidade de escopo menor que `ROOT` com papel de escrita ainda lê em `AUDIT_CASES` casos de outros bancos de dados.

Continuam valendo as [limitações listadas na 1.0.1](notas-1.0.1.md#o-que-continua-sem-proteção). Duas delas mudam para a sessão somente leitura, que não usa `DATABASE LINK` nem executa `CANCEL SAGA`.

## Validação

Tudo em máquinas Linux descartáveis no GCP (Google Cloud Platform):

- Os testes das sessões somente leitura (`ReadOnlyRestrictionsTest`, `EmbeddingReadLimitsTest` e `RpcReadOnlyLiveTest`) foram rodados sem a correção: 40 falham. Os demais guardam o que não podia mudar. Com a correção, todos passam.
- Os testes dos caminhos achados na revisão (`ReadOnlyBypassTest`, a espera por vaga em `EmbeddingReadLimitsTest` e `ReadOnlyCapChannelsTest`) falharam antes de cada correção.
- Uma revisão independente do primeiro conjunto de correções apontou os [outros caminhos](#outros-caminhos-fechados). As correções deles não passaram por nova revisão antes da publicação.

Sobre o código publicado, com o número 1.0.2:

- A suíte completa do motor passou: 3.178 testes, 19 pulados, nenhuma falha.
- As suítes dos oito SDKs (Software Development Kits) passaram contra um servidor sem autenticação, e os manifestos conferem.
- A atualização de um cluster de três nós desde a 1.0.1, um nó de cada vez e com escrita contínua, passou em 10 de 10 rodadas sem escrita perdida. Os três nós rodaram na mesma máquina.
- Um volume gravado pela imagem publicada da 1.0.1 foi aberto pela versão nova, em um nó: os registros e o índice colunar conferiram, o token de leitura criado antes passou a seguir as restrições, o embedding com chave `AXON_` passou a ser recusado no uso sem enviar nada ao provedor, e a exportação, a importação num banco de dados novo e o reinício conferiram.
- O ponta a ponta do AxonBase Enterprise 0.11.0, na execução oficial, passou: restauração a um instante com 8 verificações, backup em cluster com 13 e restauração física com 4, nenhuma falha.

Ainda não foram verificados nesta versão: os portões de desempenho e o cluster em máquinas separadas.
