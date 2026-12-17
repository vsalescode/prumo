# Tabelas no schema prumo, e não no public

As tabelas da API e o histórico do Flyway ficam no schema `prumo`, que o próprio Flyway cria na primeira subida. O Hibernate aponta para ele com `default_schema`. As migrações não citam schema, então continuam iguais.

O motivo apareceu no primeiro deploy: o Flyway só faz a primeira migração num schema vazio, e o `public` do Supabase já vem com objetos do provedor (a opção de ativar RLS automaticamente cria uma função e um gatilho ali). A API caía com "Found non-empty schema(s) public". O teste de integração agora sobe o Postgres com uma função no `public` para não deixar isso voltar.

De quebra, a Data API do Supabase só expõe o `public`, então as tabelas ficam fora dela mesmo que alguém a ligue.

## Opções consideradas

- `baselineOnMigrate`, como sugere a mensagem do Flyway: marcaria o banco como já estando na versão 1 e pularia a `V1`, que cria as tabelas. A API cairia logo depois, na validação do Hibernate.
- Desligar o RLS automático e apagar os objetos do `public` à mão: funciona hoje, mas deixa a API dependendo de um detalhe do provedor que pode mudar.
