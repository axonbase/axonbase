# AxonBase 1.1.6

## Mensagens em inglês

Com `AXON_LANG=en`, agora saem em inglês:

- os erros do AxonPL (a linguagem de funções e procedures do AxonBase), de sintaxe e de execução, inclusive o traceback;
- os erros de funções, procedures, packages e da depuração;
- as recusas de Database Link, SAGA e de consultas entre shards que apareciam só em português.

Com o idioma padrão (`pt-BR`), o texto das mensagens não muda.

Continuam em português os registros do servidor (log), as mensagens de operação (cluster, backup, restauração e linha de
comando) e os demais avisos internos.

## Leitura por Database Link que não existe

`SELECT * FROM nada.tabela`, sem um Database Link nem um banco de dados chamado `nada`, respondia uma lista vazia e criava
um banco de dados vazio. Agora falha com `database link não encontrado: nada`, como a escrita já fazia.

Quem lia de propósito um nome inexistente esperando lista vazia passa a receber esse erro.
