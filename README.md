# Prumo

[![api](https://github.com/vsalescode/prumo/actions/workflows/api.yml/badge.svg)](https://github.com/vsalescode/prumo/actions/workflows/api.yml)

Verificador de saúde de dependências. Você cola o `pom.xml` ou o `package.json` de um projeto e vê quais dependências estão desatualizadas, quais têm vulnerabilidades conhecidas e quais estão perto do fim de suporte, com uma nota geral no final.

> Em construção. Por enquanto a API lê o `pom.xml` e o `package.json` e lista as dependências declaradas.

## Stack

| Parte | Tecnologia |
|---|---|
| API | Java 21, Spring Boot 4, Flyway, springdoc-openapi |
| Front | React + Vite (em breve, pasta `web/`) |
| Banco | PostgreSQL |
| Dados externos | Maven Central, npm registry, OSV.dev, endoflife.date |

## Estrutura

```
api/        backend Spring Boot
web/        front React (em breve)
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

### Exemplo

```bash
curl -X POST http://localhost:8080/api/v1/manifests/parse \
  -H "Content-Type: application/json" \
  -d '{"type":"NPM","content":"{\"dependencies\":{\"react\":\"^19.0.0\"}}"}'
```

Erros voltam no formato da RFC 9457 (`application/problem+json`).

## Testes

```bash
cd api
./mvnw verify   # unitários, @WebMvcTest e integração com Testcontainers (precisa do Docker)
```

## Decisões de arquitetura

As decisões que não dá para deduzir lendo o código estão em [docs/adr](docs/adr):

- [API e front no mesmo repositório](docs/adr/0001-api-e-front-no-mesmo-repositorio.md)
- [O pom.xml é lido sem baixar parent nem BOM](docs/adr/0002-pom-lido-sem-baixar-parent-nem-bom.md)
- [XML com DOCTYPE é recusado](docs/adr/0003-xml-com-doctype-e-recusado.md)

Os termos do domínio (manifesto, coordenada, versão herdada etc.) estão definidos no [CONTEXT.md](CONTEXT.md).
