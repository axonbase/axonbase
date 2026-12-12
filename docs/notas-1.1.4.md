# Notas da versão 1.1.4

A 1.1.4 permite que um `DATABASE LINK` use um usuário definido num só banco de dados ou num namespace. O formato dos registros não muda.

## O que mudou

- O `/signin` por HTTP (HyperText Transfer Protocol) aceita `ns` e `db`, opcionais, além de `user` e `pass`. Com eles, entram também os usuários de namespace e de banco de dados, como já entravam pelo WebSocket. O token vale só no escopo do usuário.
- A ligação passa a enviar o `ns` e o `db` dela ao autenticar. Antes, só um usuário de escopo root servia, e o coordenador precisava guardar a senha dele.

## Como usar

No servidor remoto, crie um usuário só daquele banco de dados, com o menor papel que baste:

```sql
DEFINE USER integracao ON DATABASE PASSWORD 'uma-senha-forte' ROLES OPERATOR;
```

No coordenador, informe o usuário na ligação:

```sql
CREATE DATABASE LINK "estoque" CONNECT BY "ws://estoque:8000/rpc/ws"
  WITH ns="loja" db="estoque" user="integracao" password="uma-senha-forte";
```

Para participar de uma SAGA o papel precisa ser `operator` ou `admin`. Para só consultar, `viewer` basta.

## Atualização

- Atualize o servidor remoto primeiro: é ele que passa a aceitar `ns` e `db`. Um coordenador antigo continua funcionando com usuário root.
- Se o banco de dados remoto tiver um usuário com o mesmo nome e a mesma senha de um usuário root usado numa ligação, a ligação passa a entrar como o do banco de dados, com o papel e o alcance dele.
