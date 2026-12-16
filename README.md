# Prumo

[![api](https://github.com/vsalescode/prumo/actions/workflows/api.yml/badge.svg)](https://github.com/vsalescode/prumo/actions/workflows/api.yml)

Verificador de saúde de dependências: cole o `pom.xml` ou o `package.json` de um projeto e veja dependências desatualizadas, vulnerabilidades conhecidas, tecnologias perto do fim de suporte e uma nota geral.

> Em construção. Pronto até agora: leitura de `pom.xml` e `package.json` via API.

## Stack

| Parte | Tecnologia |
|---|---|
| API | Java 21, Spring Boot 4, Flyway, springdoc-openapi |
| Front | React + Vite (em breve, pasta `web/`) |
| Banco | PostgreSQL |
| Dados externos | Maven Central, npm registry, OSV.dev, endoflife.date |

## Estrutura

```
api/   backend Spring Boot
web/   front React (em breve)
```

## Como rodar localmente

Pré-requisitos: JDK 21 e Docker.

```bash
docker compose up -d          # Postgres local
cd api
./mvnw spring-boot:run        # API em http://localhost:8080
```

- Swagger: http://localhost:8080/swagger-ui.html
- Saúde: http://localhost:8080/actuator/health

Tudo em container (API + banco): `docker compose --profile full up --build`.

### Exemplo

```bash
curl -X POST http://localhost:8080/api/v1/manifests/parse \
  -H "Content-Type: application/json" \
  -d '{"type":"NPM","content":"{\"dependencies\":{\"react\":\"^19.0.0\"}}"}'
```

## Testes

```bash
cd api
./mvnw verify   # unitários, @WebMvcTest e integração com Testcontainers (precisa do Docker)
```

## Decisões de arquitetura

- **Parser de XML seguro**: o `pom.xml` vem do usuário, então DOCTYPE e entidades externas são bloqueados (proteção contra XXE).
- **Sem baixar parent/BOM** nesta etapa: versões que só existem no parent aparecem como `INHERITED`, e propriedades não definidas no arquivo como `UNRESOLVED`.
- **Baixo consumo de memória**: heap da JVM limitado, Serial GC, pool de conexões pequeno e virtual threads.
- **Erros no padrão RFC 9457** (`application/problem+json`).
