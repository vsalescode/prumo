# Prumo

[![api](https://github.com/vsalescode/prumo/actions/workflows/api.yml/badge.svg)](https://github.com/vsalescode/prumo/actions/workflows/api.yml)
[![web](https://github.com/vsalescode/prumo/actions/workflows/web.yml/badge.svg)](https://github.com/vsalescode/prumo/actions/workflows/web.yml)

Verificador de saúde de dependências. Na aba **Saúde do projeto**, você cola o `pom.xml` ou o `package.json` de um projeto e vê quais dependências estão desatualizadas, quais têm vulnerabilidades conhecidas e quais estão perto do fim de suporte, com uma nota geral no final.

Duas abas acompanham o que acabou de ser publicado no npm, no Maven e no PyPI: **Pacotes maliciosos**, com o malware publicado e as versões sequestradas de pacotes de verdade, e **Vulnerabilidades recentes**, com as vulnerabilidades mais recentes e a versão que corrige cada uma.

Antes de instalar o que uma IA ou um tutorial sugeriu, a aba **Esse pacote existe?** confere a lista de pacotes do npm ou do PyPI: você cola o comando de instalação, a lista ou o trecho do `package.json` ou do `requirements.txt`, confere os nomes que o Prumo leu e vê, para cada um, se ele existe, se tem registro de malware ou se é novo e pouco usado demais para confiar de olhos fechados.

Para quem está começando, a aba **Qual versão instalar** diz qual versão instalar hoje do Node, do Java, do Python, do Spring Boot, do PostgreSQL e de mais dez linguagens, frameworks e bancos, com o fim de suporte de cada uma.

O site abre numa tela inicial que diz o que cada aba mostra e leva até ela. A aba **Skill para o Claude** explica a [skill do Claude Code](#skill-para-o-claude-code) e traz os comandos para instalar. O botão de informação ao lado do tema abre a página Sobre, que conta por que o Prumo existe, como foi feito e quem fez. Teste em **https://prumodeps.pages.dev**. A documentação da API, com o Swagger para chamar os endpoints direto, fica em https://prumo-api-55jk.onrender.com/swagger-ui.html.

![Relatório de um package.json com dependências vulneráveis e atrasadas](docs/img/relatorio.png)

<details>
<summary>Mais telas</summary>

![Tela inicial com as abas do Prumo](docs/img/inicio.png)

![Tela de colar o manifesto](docs/img/colar.png)

![Relatório no tema escuro com a vulnerabilidade aberta](docs/img/relatorio-escuro.png)

![Aba Esse pacote existe? com um nome que não existe no npm e a sugestão do nome certo](docs/img/esse-pacote-existe.png)

![Aba Pacotes maliciosos com as versões sequestradas do PyPI](docs/img/comprometidos.png)

![Aba Vulnerabilidades recentes com as CVEs recentes do npm](docs/img/vulnerabilidades.png)

![Aba Qual versão instalar com a versão indicada de cada linguagem, framework e banco](docs/img/antes-de-instalar.png)

![Aba Skill para o Claude, com o que a skill faz e os comandos de instalação](docs/img/skill.png)

![Página Sobre, com o motivo do projeto e como ele foi feito](docs/img/sobre.png)

<img src="docs/img/celular.png" alt="Relatório no celular" width="320">

</details>

## Skill para o Claude Code

A pasta [skill/prumo](skill/prumo/SKILL.md) tem uma skill que faz o Claude Code consultar o Prumo enquanto trabalha no seu projeto. Antes de instalar um pacote do npm ou do PyPI, ele confere se o pacote existe e se tem registro de malware. Quando você pede, ele analisa o `pom.xml` ou o `package.json` (num projeto Gradle, só os nomes e as versões das dependências), compara o lockfile, com as dependências indiretas, com os pacotes maliciosos e as vulnerabilidades dos últimos dias e diz qual versão de Node, Java ou Python tem suporte hoje. Também diz a versão mínima que o projeto exige, com prova: cruza o `engines` de todos os pacotes do `package-lock.json` ou do `pnpm-lock.yaml`, compila o projeto Java com uma versão mais baixa para ver o que quebra e, no Python, baixa uma imagem Docker do Python na versão pedida e instala o projeto nela.

O Prumo só informa. A skill mostra o que encontrou, com a fonte e a data, e pergunta antes de instalar, trocar versão ou editar qualquer arquivo. Antes de indicar uma versão de linguagem, ela procura a que o projeto já usa (no `package.json`, no `pom.xml`, no Dockerfile e no CI) e pergunta se há uma versão obrigatória. A análise manda o manifesto para a API, então a skill pede permissão antes.

O código da skill é aberto, como o resto do projeto. Antes de instalar, dá para ler o [SKILL.md](skill/prumo/SKILL.md) e os [scripts](skill/prumo/scripts) e conferir os comandos que ela roda, o que manda para a API e quando pergunta. Os scripts rodam na sua máquina, sem acessar a rede. Se achar algo errado, abra uma [issue](https://github.com/vsalescode/prumo/issues) ou mande um pull request.

Para instalar, copie os arquivos para a pasta de skills do Claude Code:

```bash
mkdir -p ~/.claude/skills/prumo/scripts
curl -fsSL https://raw.githubusercontent.com/vsalescode/prumo/main/skill/prumo/SKILL.md -o ~/.claude/skills/prumo/SKILL.md
curl -fsSL https://raw.githubusercontent.com/vsalescode/prumo/main/skill/prumo/scripts/node-minimo.js -o ~/.claude/skills/prumo/scripts/node-minimo.js
curl -fsSL https://raw.githubusercontent.com/vsalescode/prumo/main/skill/prumo/scripts/na-faixa.js -o ~/.claude/skills/prumo/scripts/na-faixa.js
```

No PowerShell:

```powershell
New-Item -ItemType Directory -Force "$HOME\.claude\skills\prumo\scripts" | Out-Null
curl.exe -fsSL https://raw.githubusercontent.com/vsalescode/prumo/main/skill/prumo/SKILL.md -o "$HOME\.claude\skills\prumo\SKILL.md"
curl.exe -fsSL https://raw.githubusercontent.com/vsalescode/prumo/main/skill/prumo/scripts/node-minimo.js -o "$HOME\.claude\skills\prumo\scripts\node-minimo.js"
curl.exe -fsSL https://raw.githubusercontent.com/vsalescode/prumo/main/skill/prumo/scripts/na-faixa.js -o "$HOME\.claude\skills\prumo\scripts\na-faixa.js"
```

Para apontar para outra instância da API, defina `PRUMO_API_URL`.

## Stack

| Parte | Tecnologia |
|---|---|
| API | Java 21, Spring Boot 4, Flyway, springdoc-openapi |
| Front | React 19, Vite, TypeScript, Vitest, Playwright |
| Banco | PostgreSQL |
| Dados externos | Maven Central, npm registry, PyPI, OSV.dev, endoflife.date, GitHub Advisory Database |
| Teste de carga | k6, Prometheus, Grafana |

## Arquitetura

```mermaid
flowchart LR
  user([Navegador]) --> web[Front React<br/>estático]
  web -- POST /api/v1/analyses --> api[API Spring Boot]
  api --> cache[(Cache Caffeine<br/>6 h, 30 min no OSV<br/>e nos manifestos da verificação)]
  api --> db[(PostgreSQL<br/>histórico das análises)]
  cache -.-> maven[Maven Central]
  cache -.-> npm[npm registry]
  cache -.-> osv[OSV.dev]
  cache -.-> eol[endoflife.date]
  web -- GET /api/v1/alerts/* --> api
  api --> alerts[(Abas de alertas<br/>em memória)]
  job[Atualização a cada 15 min] -.-> gh[GitHub Advisory Database]
  job -.-> alerts
  web -- POST /api/v1/package-checks --> api
  cache -.-> pypi[PyPI]
  web -- GET /api/v1/releases --> api
  api --> releases[(Versões indicadas<br/>em memória)]
  job2[Atualização a cada hora] -.-> eol
  job2 -.-> releases
```

O front é só HTML, CSS e JavaScript estáticos. A API lê o manifesto, consulta os quatro serviços em paralelo e guarda cada resposta num cache em memória por 6 horas, então duas análises com as mesmas dependências só vão aos serviços na primeira. Cada análise fica registrada no banco.

As abas de alertas funcionam de outro jeito: uma tarefa agendada busca os alertas ao subir e a cada 15 minutos e guarda as abas prontas na memória. A requisição só lê essa cópia, sem chamar serviço externo nem o banco ([ADR 0009](docs/adr/0009-alertas-pelo-github-advisory-em-memoria.md)). A aba Qual versão instalar faz o mesmo com os ciclos do endoflife.date, atualizados a cada hora ([ADR 0011](docs/adr/0011-versao-indicada-pelo-endoflife-date.md)).

## Estrutura

```
api/        backend Spring Boot
load/       teste de carga com k6, e Prometheus e Grafana para acompanhar
web/        front React
skill/      skill do Prumo para o Claude Code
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

### Alertas

```bash
curl "http://localhost:8080/api/v1/alerts/compromised?ecosystem=PYPI"
curl "http://localhost:8080/api/v1/alerts/vulnerabilities?ecosystem=NPM"
```

`ecosystem` aceita `NPM`, `MAVEN` e `PYPI`. Nos comprometidos, cada pacote vem com `kind`: `HIJACKED` para uma versão sequestrada de um pacote que já existia (no registro havia pelo menos 90 dias antes do alerta, com mais de 3 versões), `MALICIOUS` para um pacote criado para atacar e `UNVERIFIED` quando o registro não respondeu. Logo depois de a API subir, as abas respondem 503 com `Retry-After` até a primeira atualização terminar.

A API do GitHub aceita 60 requisições por hora por IP sem token. As 6 chamadas a cada 15 minutos cabem nisso, mas, se o IP de saída for dividido com outros serviços, defina `GITHUB_TOKEN` com um token sem nenhuma permissão extra.

### Versões

```bash
curl http://localhost:8080/api/v1/releases
```

Para cada produto vêm o ciclo indicado (`recommended`), com a última versão, se é LTS e a data de fim de suporte; o ciclo mais novo (`newest`), só quando é outro; e o ciclo mais antigo que ainda tem suporte (`oldestSupported`). O `updatedAt` é a consulta mais antiga entre os produtos da lista. Quando um produto falhou, está atrasado ou ficou sem ciclo com suporte, `complete` vem `false` e `warnings` diz qual. Como nas abas de alertas, a rota responde 503 com `Retry-After` até a primeira atualização terminar.

### Verificação de pacotes

```bash
curl -X POST http://localhost:8080/api/v1/package-checks \
  -H "Content-Type: application/json" \
  -d '{"ecosystem":"NPM","names":["express","expresss-validator"]}'
```

`ecosystem` aceita `NPM` e `PYPI`. Cada nome volta com um `verdict`: `NOT_FOUND`, `MALICIOUS`, `SUSPICIOUS`, `ESTABLISHED` ou `UNCHECKED`, este quando um serviço não respondeu e não deu para decidir. Junto vêm os sinais que pesaram (`signals`), o "você quis dizer" de um nome que não existe (`suggestion`) e os serviços que falharam (`unavailable`). A regra está no [ADR 0012](docs/adr/0012-veredito-da-verificacao-de-pacotes.md). Uma verificação aceita até 50 nomes sem repetidos, e cada IP pode fazer 10 por minuto, numa cota separada da análise.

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

## Teste de carga

O script em [load/analises.js](load/analises.js) tem três cenários, que rodam um depois do outro com o mesmo perfil: sobem até 50 usuários simultâneos e ficam quase 3 minutos. O primeiro manda análises dos três manifestos de [load/manifestos](load/manifestos). Antes, analisa cada manifesto uma vez para encher o cache, então o que se mede é a API atendendo com o cache quente e gravando cada análise no banco. O segundo pede as rotas que respondem da memória, sorteando entre as abas de alertas de cada ecossistema e as versões da aba Qual versão instalar, depois de esperar a primeira atualização agendada. O terceiro manda verificações de pacotes, sorteando entre três listas de sete nomes do npm e do PyPI, cada uma com um nome que não existe; a primeira verificação de cada lista também fica fora da medição.

A API roda num container limitado a 1 CPU e 1 GB, com o mesmo limite de memória da JVM da imagem de produção (300 MB de heap), e o Postgres fica no mesmo Docker. Resultado de 24/12/2026:

| | Análises | Rotas em memória (alertas e versões) | Verificação de pacotes |
|---|---|---|---|
| Requisições | 36.867, nenhuma com erro | 224.056, nenhuma com erro | 191.326, nenhuma com erro |
| Vazão | 217 por segundo | 1.318 por segundo | 1.125 por segundo |
| Latência | mediana 181 ms, p95 377 ms, p99 491 ms | mediana 16 ms, p95 72 ms, p99 76 ms | mediana 15 ms, p95 91 ms, p99 105 ms |

A memória do container da API chegou a 328 MB no pico, e o heap usado ficou entre 63 MB e 123 MB. Com o cache frio, a primeira análise de um manifesto levou de 1,2 s a 2,5 s, e a primeira verificação de uma lista, de 0,5 s a 1,4 s.

Para rodar (só precisa do Docker):

```bash
docker compose -p prumo-carga -f docker-compose.yml -f load/compose.yaml --profile full --profile load up --build --abort-on-container-exit --exit-code-from k6
docker compose -p prumo-carga -f docker-compose.yml -f load/compose.yaml --profile full --profile load down -v
```

O teste roda num projeto separado, com banco próprio e sem portas no host, então não mexe no ambiente local. Ele desliga o limite por IP das análises e das verificações, porque todo o tráfego do k6 sai do mesmo endereço; o limite tem testes próprios.

### Acompanhar no Grafana

Com o perfil `grafana`, sobem também um Prometheus e um Grafana com o painel do Prumo já montado. O k6 manda os números dele para o Prometheus, que também coleta as métricas da API a cada 5 segundos. O painel mostra o teste do lado do cliente (vazão, p95, usuários e erros) e o que acontece dentro da API: latência por rota, memória, CPU, acerto e tamanho de cada cache, chamadas e latência dos serviços externos, o estado dos circuit breakers e as conexões com o banco.

```bash
docker compose -p prumo-carga -f docker-compose.yml -f load/compose.yaml --profile full --profile grafana up --build -d
docker compose -p prumo-carga -f docker-compose.yml -f load/compose.yaml --profile full --profile grafana down -v
```

O painel abre em http://localhost:3000, sem login, e o teste leva uns 10 minutos. Quando o k6 termina, o resto continua no ar até o `down -v`, então dá para olhar o painel com calma depois.

![Painel do Prumo no Grafana durante o teste de carga](docs/img/grafana.png)

As métricas só ficam expostas no teste de carga. Em produção, o actuator expõe só o health ([ADR 0010](docs/adr/0010-metricas-so-no-teste-de-carga.md)).

### Limites conhecidos

- O cache das análises guarda até 5.000 respostas por serviço durante 6 horas. O `maven-versions` é a exceção: como guarda a lista inteira de versões de cada artefato, e um artefato pode passar de 1.900 versões, o limite dele é de 20 MB de heap estimado, contando a lista, a chave e o próprio nó do cache. Coordenadas inventadas também entram nessa conta.
- O cache e o limite por IP ficam na memória de cada instância. Com mais de uma instância, os dois precisariam ir para um lugar compartilhado, como um Redis.
- A primeira análise de um manifesto depende da resposta dos serviços externos, por isso leva segundos e não milissegundos. Se um deles cair, o relatório sai parcial ([ADR 0004](docs/adr/0004-relatorio-parcial-quando-um-servico-falha.md)).
- Dependências com versão herdada do parent ou de um BOM ficam sem nota ([ADR 0002](docs/adr/0002-pom-lido-sem-baixar-parent-nem-bom.md)).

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
- [Abas de alertas pelo GitHub Advisory Database, em memória](docs/adr/0009-alertas-pelo-github-advisory-em-memoria.md)
- [Métricas da API só no teste de carga, com Prometheus e Grafana locais](docs/adr/0010-metricas-so-no-teste-de-carga.md)
- [Versão indicada pelo endoflife.date, atualizada de hora em hora](docs/adr/0011-versao-indicada-pelo-endoflife-date.md)
- [Veredito da verificação de pacotes pelo registro e pelo OSV](docs/adr/0012-veredito-da-verificacao-de-pacotes.md)

Os termos do domínio (manifesto, versão resolvida, correção no intervalo etc.) estão definidos no [CONTEXT.md](CONTEXT.md).

## Licença

[MIT](LICENSE).
