# Prumo

[![api](https://github.com/vsalescode/prumo/actions/workflows/api.yml/badge.svg)](https://github.com/vsalescode/prumo/actions/workflows/api.yml)
[![web](https://github.com/vsalescode/prumo/actions/workflows/web.yml/badge.svg)](https://github.com/vsalescode/prumo/actions/workflows/web.yml)

Verificador de saúde de dependências. Você cola o `pom.xml` ou o `package.json` de um projeto e vê quais dependências estão desatualizadas, quais têm vulnerabilidades conhecidas e quais estão perto do fim de suporte, com uma nota geral no final.

Teste em **https://prumodeps.pages.dev**.

![Relatório de um package.json com dependências vulneráveis e atrasadas](docs/img/relatorio.png)

<details>
<summary>Mais telas</summary>

![Tela de colar o manifesto](docs/img/colar.png)

![Relatório no tema escuro com a vulnerabilidade aberta](docs/img/relatorio-escuro.png)

<img src="docs/img/celular.png" alt="Relatório no celular" width="320">

</details>

## Stack

| Parte | Tecnologia |
|---|---|
| API | Java 21, Spring Boot 4, Flyway, springdoc-openapi |
| Front | React 19, Vite, TypeScript, Vitest, Playwright |
| Banco | PostgreSQL |
| Dados externos | Maven Central, npm registry, OSV.dev, endoflife.date |

## Estrutura

```
api/        backend Spring Boot
web/        front React
docs/adr/   decisões de arquitetura
CONTEXT.md  glossário do domínio
```

## Como rodar localmente

Você precisa do JDK 21 e do Docker.

```bash
docker compose up -d          # Postgres local
cd api
./mvnw spring-boot:run        # API em http://localhost:8080
```

Com a API no ar, o Swagger fica em http://localhost:8080/swagger-ui.html e o endpoint de saúde em http://localhost:8080/actuator/health.

Para subir API e banco em containers: `docker compose --profile full up --build`.

O front usa o Node 26 (a mesma versão do CI):

```bash
cd web
npm install
npm run dev                   # http://localhost:5173, repassa /api para a API local
```

Em produção o front chama a API pelo endereço em `VITE_API_URL` (definido no build), e a API precisa liberar a origem do front em `CORS_ALLOWED_ORIGINS` (várias separadas por vírgula).

### Exemplo

```bash
curl -X POST http://localhost:8080/api/v1/analyses \
  -H "Content-Type: application/json" \
  -d '{"type":"NPM","content":"{\"dependencies\":{\"lodash\":\"4.17.20\",\"react\":\"^19.0.0\"}}"}'
```

A resposta traz, para cada dependência, a versão mais recente, o atraso (patch, minor ou major), as vulnerabilidades do OSV.dev com a versão que corrige e o ciclo de suporte do endoflife.date, quando a tecnologia tem um. No topo vêm a nota de 0 a 100, o conceito de A a F e os avisos. Se algum desses serviços não responder, o relatório sai mesmo assim, com `"complete": false` e um aviso dizendo o que ficou de fora.

Cada IP pode pedir até 10 análises por minuto; passando disso, a API responde 429 com o cabeçalho `Retry-After`. Atrás de uma borda que informa o IP do cliente num cabeçalho próprio, como a Cloudflare, defina `CLIENT_IP_HEADER` com o nome dele (`CF-Connecting-IP`). Para só listar as dependências, sem consultar nada, use `POST /api/v1/manifests/parse` com o mesmo corpo.

Erros voltam no formato da RFC 9457 (`application/problem+json`).

### Como a nota é calculada

Cada dependência começa com 100 e perde pontos por atraso (3 no patch, 10 no minor, 25 no major), por vulnerabilidade (de 10 na baixa a 60 na crítica) e por estar num ciclo sem suporte (40). A nota do projeto é a média das dependências que deu para avaliar. Uma vulnerabilidade alta limita a nota a 69, e uma crítica, a 59.

## Testes

```bash
cd api
./mvnw verify       # unitários, @WebMvcTest e integração com Testcontainers (precisa do Docker)

cd web
npm test            # Vitest: regras do relatório, cliente da API e telas
npm run test:e2e    # Playwright no build de produção, com a API simulada
```

O e2e baixa o Chromium com `npx playwright install chromium`. Para usar um navegador já instalado, rode com `PW_CHANNEL=chrome` ou `PW_CHANNEL=msedge`.

## Decisões de arquitetura

As decisões que não dá para deduzir lendo o código estão em [docs/adr](docs/adr):

- [API e front no mesmo repositório](docs/adr/0001-api-e-front-no-mesmo-repositorio.md)
- [O pom.xml é lido sem baixar parent nem BOM](docs/adr/0002-pom-lido-sem-baixar-parent-nem-bom.md)
- [XML com DOCTYPE é recusado](docs/adr/0003-xml-com-doctype-e-recusado.md)
- [Relatório parcial quando um serviço externo falha](docs/adr/0004-relatorio-parcial-quando-um-servico-falha.md)
- [npm sem lockfile: vale a versão mínima do intervalo](docs/adr/0005-npm-sem-lockfile-usa-a-versao-minima-do-intervalo.md)
- [Versões do Maven pelo maven-metadata.xml](docs/adr/0006-versoes-do-maven-pelo-maven-metadata.md)
- [Tabelas no schema prumo, e não no public](docs/adr/0007-tabelas-no-schema-prumo.md)
- [IP do cliente pelo cabeçalho da borda](docs/adr/0008-ip-do-cliente-pelo-cabecalho-da-borda.md)

Os termos do domínio (manifesto, versão resolvida, correção no intervalo etc.) estão definidos no [CONTEXT.md](CONTEXT.md).
