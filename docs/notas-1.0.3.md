# Notas da versão 1.0.3

A 1.0.3 fecha o que ficou em aberto na [1.0.2](notas-1.0.2.md). Recomendada para quem usa a auditoria por IA com mais de um banco de dados: depois de um reinício, a aprovação de um caso podia executar o comando no banco de dados errado.

O formato dos registros não muda. Os casos de auditoria passam a guardar o namespace e o banco de dados de origem.

## Mudanças de comportamento

| Quem é afetado | Na 1.0.2 | Na 1.0.3 |
|---|---|---|
| Quem consulta ou decide casos de auditoria com escopo `DATABASE` ou `NAMESPACE`, ou sem autenticação | Depois de um reinício, via e decidia casos de todos os bancos de dados | Só os do banco de dados da sessão |
| Quem tem casos pendentes gravados antes sem a origem | Aprovava ou negava em qualquer banco de dados | Só pode negar |
| Quem usa a rota `/table` e trata o código 500 como falta de permissão | 500 com página de erro | 400 com o erro em JSON (JavaScript Object Notation) |

## Casos da auditoria por IA

Depois de um reinício, os casos de um banco de dados apareciam em todos os outros: `SELECT * FROM AUDIT_CASES` mostrava os comandos alheios, quem podia decidir em qualquer banco de dados decidia o caso, e a aprovação executava o comando no banco de quem aprovasse. Agora cada caso é gravado com o namespace e o banco de dados em que nasceu e volta só para eles.

| Caso gravado por versão anterior | O que acontece |
|---|---|
| O autor tinha escopo `DATABASE` | Volta ao banco de dados do autor |
| O autor tinha escopo `NAMESPACE` ou `ROOT`, ou não foi gravado | Continua em todos os bancos de dados, mas só aparece para identidades de escopo `ROOT`, para sessões sem autenticação e para a própria identidade que pediu o comando |
| Decisão sobre um caso de origem desconhecida | Só `DENIED`. Para executar o comando, peça de novo |

**Antes de atualizar:** decida os casos pendentes, para que nenhum precise ser pedido outra vez.

## Outros ajustes

- Uma sessão que passa a ser somente leitura no meio de uma transação que alterou o catálogo volta a desfazer a alteração no `CANCEL`.
- Uma sessão somente leitura que cita um banco de dados ausente enquanto o catálogo é refeito espera a releitura terminar.
- A rota `/table` responde a falta de permissão com o código 400 e o erro em JSON, como o `/sql`. Antes respondia 500 com uma página de erro.

## Durante a atualização de um cluster

Os casos de auditoria ficam em cada nó. Um nó ainda na 1.0.2 não grava a origem do caso, e o nó atualizado trata esse caso como de origem desconhecida.

## Correção às notas da 1.0.2

A consulta `outro_banco.tabela:id` devolve o registro com as regras de escopo, mas aplica as `PERMISSIONS` e as Data Rules do banco de dados da sessão, e não as da tabela citada. Vale o mesmo para `outro_banco.tabela` sem id, [limitação descrita desde a 1.0.0](notas-1.0.0.md#limitações-de-segurança-conhecidas). Um token de escopo `DATABASE` não alcança outro banco de dados.

## O que continua sem proteção

Os itens abaixo foram achados por leitura do código, sem reprodução, e já existiam antes da 1.0.2.

| Limitação | Quando acontece |
|---|---|
| Uma consulta pode ignorar as `PERMISSIONS` de uma tabela enquanto o catálogo é refeito | Num seguidor de cluster, a cada definição replicada, ou num `CANCEL` depois de uma definição. As Data Rules negam nesse caso |
| Casos da auditoria e usuários bloqueados não são replicados no cluster | Depois da troca de líder, um bloqueio ou uma decisão pode não existir no novo líder |
| Uma função `SECURITY DEFINER` troca a identidade na própria sessão | Numa conexão WebSocket com prazo de consulta, o pedido seguinte pode correr enquanto a função anterior ainda roda |

Continuam valendo as [limitações listadas na 1.0.1](notas-1.0.1.md#o-que-continua-sem-proteção).
