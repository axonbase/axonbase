# Notas da versão 1.1.3

A 1.1.3 corrige um defeito na SAGA. O formato dos registros de dados não muda, e um banco de dados criado na 1.1.2 abre na 1.1.3. O registro da SAGA ganha a lista de participantes que confirmaram o `BEGIN`.

## O que foi corrigido

- Repetir `CANCEL SAGA` ou `COMMIT SAGA` depois de uma falha no meio passa a concluir a transação. Antes, o participante que já tinha terminado recusava o comando repetido e a SAGA ficava em `RUNNING` para sempre, com os demais participantes sem compensação.
- O `CANCEL SAGA` também alcança o participante que nunca recebeu o `BEGIN SAGA`, por estar fora do ar naquele momento.

- `CANCEL SAGA` e `COMMIT SAGA` passam a alcançar os participantes que estavam na definição quando a transação abriu, mesmo que um `ALTER SAGA` tenha mudado a lista depois.
- No gateway de shards, `SHOW SAGA TRANSACTION` mostra o estado do shard menos adiantado, e o `CANCEL SAGA` retoma o shard que parou no meio da compensação.

- No gateway de shards, `CANCEL SAGA` é recusado se algum shard já confirmou, e `COMMIT SAGA` é recusado se algum já começou a compensar.

## Quem tem uma SAGA presa

Depois de atualizar o servidor que coordena a SAGA, repita o comando que falhou:

```sql
CANCEL SAGA pedido WITH CORRELATION 'ped_42';
```

Há uma exceção: uma SAGA aberta antes da 1.1.3 cujo `BEGIN` nunca chegou a um participante continua recusada, porque o registro antigo não diz quem foi avisado.

## Limites que continuam

- A SAGA não isola: a compensação devolve o valor anterior do registro, mesmo que outra gravação tenha chegado depois do passo.
- Um `BEGIN SAGA` que ainda está a caminho de um participante lento pode chegar depois de um `CANCEL SAGA`. Depois de um `BEGIN` que falhou por tempo, confira o participante com `SHOW SAGA TRANSACTION`.
- Se um participante já confirmou a correlação, o `CANCEL SAGA` continua recusado.
- Os demais limites da [1.1.2](notas-1.1.2.md) continuam valendo.
