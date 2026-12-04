# Defeitos a corrigir na 1.0.4

Achados na 1.0.3 durante a produção do treinamento 02 (03/12/2026). Ordem do dono: corrigir todos.
Provas em `axonbase-academy/videos/02-axonql-fundamentos/saidas/` (`topico-N.log` e `sondagens/`).

Regra geral para as decisões de comportamento: **nada pode ser aceito e ignorado, nem falhar em silêncio**. Quando o motor não implementa algo, recusa com erro claro. Valem a documentação do site e o código atual como referência do que cada recurso promete.

## Grupo 1: ligações, tipos e conversões

1. Campo que recebe `cliente:ana` é gravado como texto: `cliente.nome` volta nulo, `FETCH` não expande, `type::is::record` é falso. Dados já gravados precisam continuar legíveis, e um texto comum parecido com identificador (`'a:b'`) não pode virar ligação.

   **Resolvido.** A ligação guardada em campo é marcada no disco com `$record`, preservando o tipo da chave. O `id` do próprio registro continua texto, e o JSON (JavaScript Object Notation) entregue ao cliente não muda.
   - Dado gravado até a 1.0.3 continua texto, sem migração. Filtros, ordenação, agrupamento e `DISTINCT` tratam esse texto e a ligação como o mesmo valor.
   - Navegação (`dono.nome`), `FETCH` e travessias passam a funcionar sobre ligações novas, inclusive em `PERMISSIONS` e Data Rules. Uma política que antes negava porque a navegação dava nulo pode passar a liberar, e uma com negação (`dono.bloqueado != true`) pode passar a negar.
   - Texto antigo não é seguido por navegação, `FETCH` nem política: continua como na 1.0.3 até ser regravado como ligação.
   - Em AxonPL, a ligação vale o mesmo que o texto em `==`, `!=`, `in`, chave de dicionário, métodos de texto e `json.dumps`. `type(valor)` continua informando `record`, e a ligação usada como chave ou item de conjunto passa a ser o texto.
   - `NOT CONTAINS` e `NOT IN` de um campo com ligação contra texto ou objeto procuram o texto da ligação, e não liberam o que antes bloqueavam.
   - `type::is::string` sobre ligação nova responde falso.
   - A exportação lógica, a compensação de saga e a escrita em participante remoto emitem a ligação como literal.
   - Voltar para a 1.0.3: chave de texto que não parece número é lida como ligação; chave numérica ou de outro tipo aparece como objeto `{"$record": [...]}`.

2. Coluna `decimal` aceita texto; `uuid` e tipo inexistente são aceitos sem validar.
3. `<tipo> campo` usa o nome do campo, não o valor (inclui `<string> id`).
4. `<datetime> 'texto'` continua texto; `<float> 'abc'` e `<number> '12'` falham com mensagem confusa. Converter quando o texto for válido e recusar com mensagem clara quando não for.

## Grupo 2: definição de tabelas e restrições

5. `CHECK` de coluna com função (`string::len(codigo) >= 5`) aceita valor inválido.
6. `ALTER TABLE ... ADD CONSTRAINT nome CHECK (...)` cria uma coluna chamada `CONSTRAINT`.
7. `MODIFY COLUMN ... NULL` não retira o `NOT NULL`.
8. `FOREIGN KEY (...) REFERENCES` no nível da tabela é aceito e ignorado: recusar.
9. `DEFINE FIELD` sobre coluna com `NOT NULL` tira a restrição em silêncio.
10. `MODIFY COLUMN` de tipo não confere os dados existentes: recusar se algum registro não couber.
11. `DROP COLUMN` não apaga os valores gravados.

    Complemento: como os valores agora saem, `DROP COLUMN` é recusado quando a coluna é citada em `PERMISSIONS`, Data Rule, `CHECK`, `ASSERT` de outra coluna ou evento, e o erro diz onde. A procura é por nome e erra para o lado da recusa.

12. `SELECT` em tabela removida devolve `[]` e a recria; `ALTER TABLE` com nome errado cria a tabela. Leitura nunca cria; `ALTER` em tabela inexistente é erro.

## Grupo 3: gravação e consultas

13. `INSERT INTO t VALUES (...)` sem lista de colunas responde `[]` e não grava: recusar.
14. `UPSERT` com `SET estoque = estoque + 1` em registro inexistente falha com "recebeu table".
15. `UPDATE ONLY` ignora o `ONLY`; `ONLY` em `SELECT` deve seguir uma regra única e documentada.
16. `RETURN DIFF`, `RETURN <campo>` e `RETURN <expressão>` são ignorados: implementar ou recusar.
17. `ORDER BY` por apelido de campo simples é ignorado.
18. `?:` é aceito e sempre devolve `null`.
19. `START -1` devolve erro interno.
20. `5 IN 1..10` devolve `null`.
21. Data comparada com texto devolve todos os registros; `preco < '10'` também. Comparação entre tipos incompatíveis não pode selecionar tudo.
22. Variável inexistente não dá erro.
23. Funções não validam argumentos (`math::round('doze')` devolve 0, `string::uppercase()` devolve vazio, argumento a mais é ignorado).
24. `SELECT ... FROM type::record(...)` é erro de sintaxe.
25. `HAVING` sem `GROUP` dá mensagem errada; campo solto ao lado de agregado vem de um registro qualquer; `WHERE sum(x) > n` devolve `[]`; `HAVING` por coluna não agrupada não filtra nem avisa.
26. `SELECT * FROM comprou` devolveu `[]` depois de um `RELATE` (investigar antes de corrigir).
27. `UPSERT id ... WHERE` cria o registro mesmo com condição não atendida (investigar; manter se for intencional e documentado).

## Achados durante a correção do item 1

28. **Segurança.** Caminho cujo primeiro campo falta (ou é nulo) lia o campo de mesmo nome do próprio registro: com a Data Rule `dono.equipe = 'a'`, um registro sem `dono` e com `equipe = 'a'` era liberado. Valia também para `PERMISSIONS` e `WHERE`.

    **Resolvido.** O caminho dá nulo. Só o nome da tabela do próprio registro continua valendo como qualificador (`tabela.campo`), e o apelido de `FROM`, `JOIN`, `UPDATE` e `DELETE` passa a ser resolvido na leitura do comando. Com apelido, `apelido.campo` é sempre o campo da tabela, mesmo que exista um campo com o nome do apelido. Consultas ou políticas que dependiam do comportamento antigo passam a não selecionar o registro; as com negação (`dono.bloqueado != true`) continuam aceitando o nulo.

29. A base em arquivo (`FileBackend`) gravava valor vazio como `"chave":` (aresta sem propriedades, entradas de índice) e valores binários crus, e depois não reabria.

    **Resolvido.** O que não é JSON vai em base64 dentro de um texto marcado. Um arquivo da 1.0.3 com valor vazio ou com o marcador de um byte abre sem perda. Outro conteúdo binário gravado cru pela 1.0.3 (índices full-text, columnar, geoespacial e vetorial) já tinha bytes perdidos na gravação: a abertura continua recusada, agora com mensagem própria. Arquivo ilegível por erro de leitura deixa de ser tratado como base vazia. A 1.0.3 não lê os valores em base64.
