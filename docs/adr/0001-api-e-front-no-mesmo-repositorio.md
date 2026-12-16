# API e front no mesmo repositório

A API (Spring Boot, em `api/`) e o front (React, em `web/`) ficam num repositório só. O front depende do formato do relatório que a API devolve, então os dois costumam mudar no mesmo PR. Cada parte tem o próprio workflow de CI, que só roda quando a pasta dela muda.

## Opções consideradas

- Dois repositórios (`prumo-api` e `prumo-web`): uma mudança no relatório viraria dois PRs que precisam entrar juntos, e a documentação ficaria dividida.
