# Notas da versão 1.1.3

A 1.1.3 corrige um defeito na SAGA. O formato dos registros não muda: um banco de dados criado na 1.1.2 abre na 1.1.3.

## O que foi corrigido

- Repetir `CANCEL SAGA` ou `COMMIT SAGA` depois de uma falha no meio passa a concluir a transação. Antes, o participante que já tinha terminado recusava o comando repetido e a SAGA ficava em `RUNNING` para sempre, com os demais participantes sem compensação.
- O `CANCEL SAGA` também alcança o participante que nunca recebeu o `BEGIN SAGA`, por estar fora do ar naquele momento.

## Quem tem uma SAGA presa

Depois de atualizar o servidor que coordena a SAGA, repita o comando que falhou:

```sql
CANCEL SAGA pedido WITH CORRELATION 'ped_42';
```

## Limites que continuam

- A SAGA não isola: a compensação devolve o valor anterior do registro, mesmo que outra gravação tenha chegado depois do passo.
- Se um participante já confirmou a correlação, o `CANCEL SAGA` continua recusado.
- Os demais limites da [1.1.2](notas-1.1.2.md) continuam valendo.
