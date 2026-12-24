---
name: prumo
description: Confere dependências com a API pública do Prumo. Use antes de instalar pacotes do npm ou do PyPI (npm install, pip install, um nome novo no package.json ou no requirements.txt), ao adicionar ou atualizar dependências, ao escolher a versão de Node, Java, Python, Spring Boot, PostgreSQL e outros, quando o usuário perguntar se o projeto está desatualizado, tem vulnerabilidade ou usa pacote malicioso, e quando quiser saber a versão mínima de Node, Java ou Python que o projeto exige ou quais dependências sobram. Mostra o que o Prumo encontrou e pergunta antes de mudar qualquer coisa.
---

# Prumo

O Prumo (https://prumodeps.pages.dev) junta dados públicos sobre dependências: se um pacote existe no npm ou no PyPI, se tem registro de malware, quais vulnerabilidades e pacotes maliciosos saíram nos últimos dias, quanto um projeto está atrasado e qual versão de cada linguagem, framework e banco tem suporte hoje. As fontes são os registros de pacotes, o OSV.dev, o GitHub Advisory Database e o endoflife.date.

Responda no idioma do usuário. Os textos que a API devolve (sinais, avisos, erros) vêm em português.

## Regras

1. Os dados do Prumo ajudam a decidir, e a decisão é do usuário. Nunca instale, remova, troque versão nem edite manifesto só porque o Prumo apontou algo. Mostre o achado com a fonte e a data, diga o que você propõe e pergunte. A exceção é um pacote com veredito `NOT_FOUND` ou `MALICIOUS`: não rode a instalação dele, e explique por quê.
2. O que o projeto já exige vem antes da recomendação. Antes de sugerir uma versão de linguagem, framework ou banco, procure a versão que o projeto fixa (lista em "Versão de linguagem, framework ou banco"). Se encontrar, parta dela. Se não encontrar, pergunte se o projeto precisa de uma versão específica antes de indicar a do Prumo.
3. Quando a API não responde, o resultado é que não deu para conferir. Timeout, erro de rede, resposta 5xx, 503 ou veredito `UNCHECKED` entram nesse caso. Diga isso ao usuário. Nunca conclua que um pacote não existe, ou que está seguro, sem uma resposta que diga isso.
4. Poucas chamadas. Cada IP pode fazer 10 análises e 10 verificações de pacotes por minuto. Mande a lista inteira numa verificação só (até 50 nomes), nunca um pacote por chamada. Se vier 429, espere os segundos do cabeçalho `Retry-After` e tente uma vez. Se vier 429 de novo, pare e avise. Não chame a mesma rota em loop.
5. Pergunte antes de enviar o manifesto. A análise manda o conteúdo inteiro do `pom.xml` ou do `package.json` para a API, que registra cada análise. Em projeto privado o arquivo pode ter nomes internos, então peça permissão antes. A verificação de pacotes envia só nomes: os que vão ser instalados ou, na procura por malware já instalado, os das dependências diretas, que num projeto privado podem incluir nomes internos. Nesse segundo caso, pergunte antes. Alertas e versões não enviam nada do projeto.

## Como chamar a API

Endereço: a variável `PRUMO_API_URL`, se existir; senão `https://prumo-api-55jk.onrender.com`. A documentação completa fica em `/swagger-ui.html`.

Use `curl` com `-m 60`. Para POST, grave o corpo JSON num arquivo e mande com `--data "@caminho"`, com o `@` dentro das aspas: sem elas, o PowerShell lê o `@` como splatting e recusa o comando. No PowerShell, chame `curl.exe`, porque `curl` ali é outro comando.

```bash
curl -sS -m 60 -X POST "$URL/api/v1/package-checks" -H "Content-Type: application/json" --data "@$CORPO"
```

Grave o corpo na pasta temporária do sistema (`${TMPDIR:-/tmp}` no bash, `$env:TEMP` no PowerShell), nunca dentro do projeto, e apague o arquivo depois da chamada: na análise ele tem o manifesto inteiro e poderia acabar num commit. Nos exemplos, `$URL` é o endereço da API e `$CORPO` é o caminho do arquivo:

```bash
URL=${PRUMO_API_URL:-https://prumo-api-55jk.onrender.com}
CORPO=${TMPDIR:-/tmp}/prumo-corpo.json
```

Para a análise, o corpo leva o manifesto inteiro como texto, e escrever esse JSON à mão quebra nas aspas e nas quebras de linha. Gere o arquivo com o Node, se houver, ou com o Python. No Windows, `python` pode abrir a Microsoft Store em vez do Python; nesse caso, use o Node ou o PowerShell:

```bash
node -e "const fs=require('fs');fs.writeFileSync(process.argv[3],JSON.stringify({type:process.argv[2],content:fs.readFileSync(process.argv[1],'utf8')}))" package.json NPM "$CORPO"
python -c "import json,sys;json.dump({'type':sys.argv[2],'content':open(sys.argv[1],encoding='utf-8').read()},open(sys.argv[3],'w',encoding='utf-8'))" pom.xml MAVEN "$CORPO"
```

No PowerShell 5.1, leia o arquivo pelo .NET. Com `Get-Content`, o `ConvertTo-Json` transforma o texto num objeto e a API responde 400:

```powershell
$URL = if ($env:PRUMO_API_URL) { $env:PRUMO_API_URL } else { 'https://prumo-api-55jk.onrender.com' }
$CORPO = "$env:TEMP\prumo-corpo.json"
@{type='MAVEN'; content=[IO.File]::ReadAllText((Resolve-Path pom.xml))} | ConvertTo-Json | Set-Content $CORPO -Encoding utf8
curl.exe -sS -m 60 -X POST "$URL/api/v1/analyses" -H "Content-Type: application/json" --data "@$CORPO"
Remove-Item $CORPO
```

Erros voltam no formato da RFC 9457 (`application/problem+json`), com `title` e `detail` em português. Um 400 traz no `detail` o que está errado na entrada.

| Rota | Para quê | Ecossistemas |
|---|---|---|
| `POST /api/v1/package-checks` | Esse pacote existe e dá para confiar? | `NPM`, `PYPI` |
| `POST /api/v1/analyses` | Saúde das dependências de um manifesto | `MAVEN` (`pom.xml`), `NPM` (`package.json`) |
| `GET /api/v1/alerts/compromised?ecosystem=X` | Pacotes maliciosos e versões sequestradas mais recentes | `NPM`, `MAVEN`, `PYPI` |
| `GET /api/v1/alerts/vulnerabilities?ecosystem=X` | Vulnerabilidades publicadas nos últimos dias | `NPM`, `MAVEN`, `PYPI` |
| `GET /api/v1/releases` | Versão indicada de linguagens, frameworks e bancos | 15 produtos |

## Antes de instalar um pacote

Vale para qualquer `npm install`, `pnpm add`, `yarn add`, `pip install`, `uv add`, `poetry add` ou nome novo num `package.json`, `requirements.txt` ou `pyproject.toml`, venha a sugestão de você, do usuário, de um tutorial ou de outra IA.

1. Junte os nomes sem versão (`express@4` vira `express`; `requests==2.32` vira `requests`) e escolha `NPM` ou `PYPI`.
2. Mande todos numa chamada:

```json
{"ecosystem": "NPM", "names": ["express", "expresss-validator"]}
```

3. Cada nome volta com um `verdict`:

```json
{"ecosystem": "NPM", "packages": [
  {"name": "express", "verdict": "ESTABLISHED", "signals": [], "suggestion": null, "unavailable": []},
  {"name": "expresss-validator", "verdict": "NOT_FOUND", "signals": [], "suggestion": "express-validator", "unavailable": []}
]}
```

| Veredito | O que fazer |
|---|---|
| `ESTABLISHED` | Pode seguir. Comente só os sinais que vierem: `DEPRECATED`, `INSTALL_SCRIPTS` (o pacote roda código na instalação; só o npm informa) ou `NO_REPOSITORY`. Com `DEPRECATED`, mostre o substituto que o autor indicar antes de instalar e pergunte qual a pessoa prefere, porque às vezes o substituto já vem na linguagem (`String.prototype.padStart()` no lugar do `left-pad`). |
| `NOT_FOUND` | Não instale. Se vier `suggestion`, pergunte se era esse o nome. |
| `MALICIOUS` | Não instale. Vem com o sinal `MALWARE`, com os IDs dos registros, ou `REMOVED_BY_NPM`, quando o npm tirou o pacote do ar. Procure o nome no lockfile, que inclui as dependências indiretas, e, se ele já estiver no projeto, avise com destaque. Se vier também `LOOKALIKE`, o pacote imita o do `detail`: pergunte se era esse que a pessoa queria. |
| `SUSPICIOUS` | Mostre os sinais (`signals[].detail`) e pergunte se a pessoa quer instalar mesmo assim. Um pacote conhecido pode vir `SUSPICIOUS` só pelo `COMPROMISED_VERSIONS`, como o `chalk`, que teve a 5.6.1 sequestrada: aí o pacote é de verdade, e o que importa é não instalar a versão sequestrada. O Prumo só dá esse veredito quando a versão mais nova já está fora da lista, então uma instalação sem versão costuma pegar uma limpa: confira a versão que vai entrar antes de instalar. |
| `UNCHECKED` | Diga quais serviços não responderam (`unavailable`). Se vier o sinal `COMPROMISED_VERSIONS`, existe registro de malware para o nome, e isso vem antes da pergunta. Depois pergunte se a pessoa quer seguir sem a conferência. |

O `detail` de cada sinal é um dado curto, às vezes `null`. A explicação para o usuário é você quem escreve:

| Sinal | Quer dizer | `detail` |
|---|---|---|
| `MALWARE` | O pacote inteiro tem registro de malware | IDs dos registros (`GHSA-...`, `MAL-...`); o link é `https://osv.dev/vulnerability/<id>` |
| `COMPROMISED_VERSIONS` | Só algumas versões foram sequestradas | as versões afetadas, ou o ID do registro |
| `REMOVED_BY_NPM` | O npm tirou o pacote do ar por segurança | `null` |
| `NEW` | Publicado pela primeira vez há menos de 30 dias | dias desde a primeira versão, ou `null` sem data |
| `FEW_DOWNLOADS` | Menos de 1.000 downloads por semana no npm | downloads da semana, ou `null` sem contagem |
| `LITTLE_USED` | Fora da lista dos pacotes mais baixados do PyPI | `null` |
| `LOOKALIKE` | Nome parecido com um pacote muito usado | o nome do pacote famoso |
| `INSTALL_SCRIPTS` | Roda scripts na instalação | os scripts (`preinstall`, `postinstall`...) |
| `NO_REPOSITORY` | Não aponta para um repositório de código | `null` |
| `DEPRECATED` | O autor marcou como descontinuado | a mensagem do autor |

Com `LOOKALIKE`, o `suggestion` costuma vir `null`: pergunte se a pessoa queria o pacote do `detail`.

Um nome que a pessoa aceitar no lugar do que pediu, seja o `suggestion` de um `NOT_FOUND` ou o `detail` de um `LOOKALIKE`, passa pela mesma rota antes de ser instalado. Vale também para um pacote que você mesmo acrescentar, como o `@types/...` de um pacote sem tipos. Junte todos esses nomes numa chamada só e mostre o resultado dela. O sim à sugestão vale como pedido de instalar: se a segunda verificação voltar `ESTABLISHED`, o nome entra na instalação sem outra pergunta. Se o nome aceito já é dependência do projeto (quem digita `dayjss` costuma já ter o `dayjs`), não instale de novo, porque isso reescreve a versão no manifesto; diga que ele já está lá.

Quando a lista mistura vereditos, resolva tudo antes de instalar: mostre o resultado de cada nome, faça as perguntas e confira os nomes aceitos. Depois rode uma instalação só, com os `ESTABLISHED` que o usuário pediu e os que ele aceitou. Os que ele pediu não precisam de outra confirmação, porque foi ele quem pediu. Instalar tudo de uma vez evita mexer duas vezes no lockfile. Depois, rode os testes do projeto, ou ao menos importe os pacotes novos.

Use a ferramenta do lockfile: `uv add` com `uv.lock`, `poetry add` com `poetry.lock`, `pnpm add` com `pnpm-lock.yaml`. Com `pip install` num projeto que tem `requirements.txt` e `pyproject.toml`, atualize os dois, mas olhe o cabeçalho do `requirements.txt` antes: se ele foi gerado (`pip-compile`, `uv export`), gere de novo pela ferramenta em vez de editar à mão. Siga o jeito como o projeto fixa versões (`==` ou intervalo). Se a ferramenta não estiver instalada, pergunte antes de instalar. A verificação confere só os nomes pedidos: os pacotes que eles trazem junto ficam sem conferência. Liste os novos que apareceram no lockfile e ofereça conferir esses também (até 50 por chamada).

Num monorepo, rode a instalação na pasta do `package.json` que vai receber o pacote, e procure um `MALICIOUS` no lockfile dessa pasta (ou no da raiz, se for um workspace). Se o nome não estiver lá, diga que conferiu e que ele não está no projeto.

A verificação não cobre Maven. Para dependência Maven nova, diga que o Prumo não confere a existência dela e siga para os alertas.

## Saúde das dependências do projeto

Use esta seção quando o usuário quiser saber o que atualizar ou pedir uma revisão das dependências. Uma pergunta ampla, como "meu projeto está desatualizado? tem vulnerabilidade ou pacote malicioso?", pede esta seção, a dos alertas recentes e a de versão de linguagem, framework ou banco, nessa ordem, numa resposta só. Os passos:

1. Peça permissão para enviar o manifesto (regra 5).
2. Mande o arquivo inteiro como texto. A API lê `pom.xml` e `package.json`, até 300 dependências. Ela não lê `build.gradle`: num projeto Gradle, monte na pasta temporária um `pom.xml` só com o `groupId`, o `artifactId` e a versão de cada dependência declarada (`implementation 'g:a:v'` no Groovy, `implementation("g:a:v")` no Kotlin, `libs.x` vindo do `gradle/libs.versions.toml`, versões em variável já resolvidas) e mande esse arquivo, dizendo na pergunta de permissão que só esses nomes vão para a API. Se o projeto usa o plugin `org.springframework.boot`, ponha a versão dele como `<parent>` `spring-boot-starter-parent`, porque as dependências do Spring vêm sem versão. As que vêm de um BOM ou `platform()` ficam sem versão e sem comparação. Ela também não lê Python; veja "No Python", depois dos passos:

```json
{"type": "NPM", "content": "<conteúdo do package.json>"}
```

3. A resposta traz `score` (0 a 100), `grade` (A a F), `summary` e, para cada dependência em `dependencies`: `coordinate` (o nome no npm; `groupId:artifactId` no Maven), `declaredVersion`, `resolvedVersion`, `latestVersion`, `update`, `vulnerabilities` (com `severity`, `fixedIn` e `fixedWithinRange`) e `support` (com `endOfLife` e `eolDate`). Alguns campos pedem cuidado:
   - no npm, `resolvedVersion` é a menor versão que o intervalo aceita (`^8.4.3` vira `8.4.3`), porque a API não recebe o lockfile. A versão instalada de verdade está no lockfile;
   - `update: NONE` com `latestVersion` maior quer dizer que o intervalo já aceita a mais nova (`^1.93.0` aceita a `1.96.0`), e basta atualizar o lockfile com `npm update <nome>` (sem o nome, ele atualiza todas as dependências de uma vez), que instala pacotes, então pergunte antes e rode os testes depois. Os outros valores são `PATCH`, `MINOR` e `MAJOR`;
   - `versionStatus: INHERITED` é uma dependência Maven sem versão no pom, que vem do parent ou do BOM. Ela fica sem nota e sem vulnerabilidades, e entra em `summary.unknown`;
   - `scope: parent` é o próprio parent, como o `spring-boot-starter-parent`. Subir o parent muda de uma vez as versões de todas as dependências herdadas.
4. Proponha uma ordem, sem sair atualizando tudo:
   - vulnerabilidade `CRITICAL` ou `HIGH` com `fixedIn`: a versão que corrige. Com várias vulnerabilidades, a que resolve todas é a maior `fixedIn` da mesma linha de versões. `support.latestInCycle` é a mais nova do ciclo em uso e costuma ser o melhor alvo, melhor que um `latestVersion` de outra versão principal;
   - dependência num ciclo sem suporte (`support.endOfLife`);
   - atrasos `MAJOR`, avisando que mudam API e pedem leitura das notas de versão;
   - `MINOR` e `PATCH`, que costumam ser seguros.
5. `fixedWithinRange: true` quer dizer que o intervalo declarado já aceita a versão corrigida. Antes de sugerir mudança, confira no lockfile se a versão instalada já é a corrigida.
6. Leia `warnings` sempre. Com `complete: true`, os avisos só explicam o relatório (como as dependências herdadas, que não tiveram a versão comparada). Com `complete: false`, algum serviço não respondeu e parte do relatório ficou de fora: diga isso.
7. A análise só olha as dependências declaradas no manifesto. Nada de transitivas, e no Maven nada do que vem pelo parent ou BOM. `vulnerable: 0` não quer dizer que o projeto está livre de vulnerabilidade: diga isso ao usuário e complete com os alertas recentes, abaixo.

Para cada mudança, pergunte antes de editar o manifesto e rode os testes do projeto depois.

No Python, a análise não existe. Para saber o que está atrasado, `pip list --outdated` com o Python do ambiente virtual (`.venv/bin/` no Linux e no macOS, `.venv\Scripts\` no Windows; num ambiente criado pelo uv, que não tem pip, `uv pip list --outdated` ou `uv tree --outdated`) consulta o PyPI sem instalar nada; pergunte antes, porque manda os nomes ao PyPI. Para vulnerabilidades, sobram os alertas recentes, que cobrem só as últimas semanas. Diga isso. Uma auditoria completa pede o `pip-audit`, que precisa ser instalado: ofereça, num ambiente temporário.

## Alertas recentes que tocam o projeto

Quando o usuário perguntar se o projeto foi afetado por algum ataque ou vulnerabilidade recente:

1. Descubra os ecossistemas do projeto (`package.json`: `NPM`; `pom.xml` ou `build.gradle`: `MAVEN`; `requirements.txt` ou `pyproject.toml`: `PYPI`).
2. Busque `compromised` e `vulnerabilities` de cada um. As respostas têm dezenas de KB; grave num arquivo e procure nelas os nomes das dependências. A lista fica em `packages` nos comprometidos e em `vulnerabilities` nas vulnerabilidades, e cada vulnerabilidade tem os próprios `packages`.
3. Compare com tudo o que o projeto instala, porque o ataque costuma vir por dependência transitiva. No npm e no Python, o lockfile tem a lista completa (`package-lock.json`, `pnpm-lock.yaml`, `yarn.lock`, `poetry.lock`, `uv.lock`). No `pnpm-lock.yaml`, os nomes ficam em `packages:`, como `nome@versão:`, entre aspas simples quando o nome tem escopo (`'@scope/nome@versão':`); em `snapshots:`, a chave pode ter um sufixo com os peers, como `(react@19.2.0)`. O `uv.lock` e o `poetry.lock` podem ter mais de uma versão do mesmo pacote, uma para cada versão do Python; a instalada de verdade é a do ambiente virtual (`importlib.metadata`, em "O que o projeto exige", Python). No PyPI, compare os nomes normalizados: maiúsculas, `_` e `.` contam como `-` (`Typing_Extensions` é `typing-extensions`). O Maven não tem lockfile, e o nome no alerta é `groupId:artifactId`:
   - se o projeto usa um parent ou BOM, como o `spring-boot-starter-parent`, as versões das transitivas mais comuns (Tomcat, Jackson, Netty, Spring) são propriedades do pom do BOM (`<tomcat.version>`). Ele costuma estar em `~/.m2/repository`, ou em `https://repo1.maven.org/maven2/`, no caminho do `groupId`;
   - no Gradle, `./gradlew dependencies --configuration runtimeClasspath` (e `testRuntimeClasspath`) mostra a árvore com as versões resolvidas (num multiprojeto, rode `./gradlew :app:dependencies` para cada subprojeto, porque sem o prefixo ele mostra só a raiz), e um `gradle.lockfile`, se existir, serve de lockfile. O wrapper baixa a distribuição do Gradle na primeira vez e cria `.gradle/` no projeto: pergunte antes e, se a pasta não existia, apague no fim;
   - para a lista completa no Maven, `mvn dependency:list` resolve a árvore, mas baixa dependências. Pergunte antes de rodar. Se o `~/.m2` já tem tudo, porque o projeto compila nesta máquina, `-o` roda sem baixar nada, desde que o `maven-dependency-plugin` também esteja lá; se não estiver, o Maven falha avisando do modo offline, e aí rodar sem `-o` baixa o plugin, o que pede outra pergunta. Com `-DoutputFile`, use um caminho absoluto na pasta temporária, porque um caminho relativo cai dentro do projeto. A lista inclui todos os escopos, inclusive `test`, e cada linha tem o formato `groupId:artifactId:tipo:versão:escopo`, às vezes seguido de `-- module ...`.
4. Para cada nome que bater, confira se a versão instalada está na faixa afetada (`affectedRanges` nos comprometidos, `packages[].affectedRange` nas vulnerabilidades). Um alerta pode ter várias faixas, uma por linha de versões. Nas vulnerabilidades, cada faixa vem numa entrada própria de `packages`, com o mesmo `name` e o `fixedIn` daquela linha: junte as faixas do nome numa chamada do script e, se bater, informe o `fixedIn` da entrada que cobre a versão instalada. Se nenhuma faixa cobre a versão do projeto, ele não afeta. `kind: HIJACKED` é uma versão sequestrada de um pacote de verdade; trate esses primeiro. Não compare de cabeça: o script `scripts/na-faixa.js`, na pasta desta skill, recebe o ecossistema (`npm`, `maven` ou `pypi`), a versão e uma ou mais faixas, e diz se a versão cai em alguma:

   ```bash
   node "<pasta da skill>/scripts/na-faixa.js" maven 11.0.27 ">= 11.0.0-M18, < 11.0.29" ">= 10.1.20, < 10.1.62"
   ```

   No npm ele usa o `semver` do npm. No Maven usa o comparador do próprio Maven, que entende qualificadores como `-M18` e `-RC1`. Ele acha o comparador no wrapper baixado em `~/.m2/wrapper`, no `MAVEN_HOME` ou no `mvn` do PATH, então roda de qualquer pasta, e precisa de um `java` no PATH ou no `JAVA_HOME`. No PyPI segue a ordem do PEP 440 para os casos comuns (`a`, `b`, `rc`, `.post`, `.dev`). Quando não consegue comparar, sai com código 2 e diz por quê; aí confira à mão e diga que conferiu assim.
5. Quando a versão está na faixa, veja se o projeto usa a parte afetada. O `summary` costuma nomear o componente (um módulo, uma classe, uma opção de configuração). Procure esse nome no código e na configuração e diga o que achou. Se a parte não é usada, a urgência cai, mas a correção continua valendo.
6. Proponha a correção mais simples. No Maven, se a versão vem do parent ou do BOM, veja se a versão seguinte do parent já traz a corrigida (a propriedade no pom do BOM novo, em `https://repo1.maven.org/maven2/`). Subir o parent é melhor que fixar a propriedade à mão, que fica esquecida depois. Antes de propor uma versão, confira se ela não está numa faixa de comprometidos: a mais nova do `pymilvus` saiu logo depois da sequestrada.
7. Relate só o que bateu, ou seja, o nome com a versão dentro da faixa. Um nome que aparece num alerta grave mas com a versão fora da faixa pode ir numa linha, para mostrar que foi conferido. Para o que bateu, dê o link (`url`) e a versão que corrige (`fixedIn`), quando houver. Se nada bater, diga quantos alertas foram conferidos e a data de `updatedAt`. Se `complete` vier `false`, a última atualização da lista falhou: diga isso e leia `warnings`, porque a lista pode estar desatualizada.

Um pacote malicioso publicado antes desses dias, e que continua instalado, escapa das listas. Quando a pergunta for sobre pacote malicioso, confira também as dependências diretas do npm e do PyPI na verificação de pacotes (`dependencies` e `devDependencies` do `package.json`, ou o `requirements.txt`), até 50 nomes por chamada, depois de pedir permissão (regra 5). Para o que já está instalado, só importam os sinais `MALWARE`, `REMOVED_BY_NPM` e `COMPROMISED_VERSIONS`; os de pacote novo ou pouco usado servem para decidir uma instalação nova. Com `COMPROMISED_VERSIONS`, compare as versões do `detail` com a do lockfile: separe o `detail` nas vírgulas e passe cada versão como uma faixa do `na-faixa.js` (`node "<pasta da skill>/scripts/na-faixa.js" npm 5.6.2 5.6.1`), que trata uma versão solta como `= 5.6.1`. O `detail` pode misturar versões e IDs de registro (`5.6.1, MAL-2025-47`): passe ao script só as versões. Para cada ID, as versões estão em `https://osv.dev/vulnerability/<id>`: mande o link e diga que a versão instalada precisa ser conferida ali. Um nome interno, que não está no registro público, volta `NOT_FOUND`, e isso é esperado. A verificação não cobre Maven: para as dependências Maven, diga na resposta que a conferência de malware ficou só nas listas recentes.

Na pergunta ampla, as permissões da análise e da verificação podem ir numa pergunta só, dizendo o que cada uma envia.

Essas listas trazem só as publicações mais recentes, então não substituem uma auditoria completa. Para ver todas as vulnerabilidades conhecidas das dependências diretas, use a análise.

## Versão de linguagem, framework ou banco

`GET /api/v1/releases` traz, para cada produto: `recommended` (o LTS mais novo com suporte ou, sem LTS, o ciclo mais novo com suporte, com `latest`, `lts` e `eolDate`), `newest` (só quando é outro ciclo) e `oldestSupported`. Os produtos são `NODEJS`, `JAVA` (Eclipse Temurin), `PYTHON`, `GO`, `DOTNET`, `PHP`, `KOTLIN`, `SPRING_BOOT`, `DJANGO`, `REACT`, `ANGULAR`, `VUE`, `NEXTJS`, `POSTGRESQL` e `MYSQL`.

Antes de recomendar, procure a versão que o projeto já usa ou exige:

- Node: `engines` no `package.json`, `.nvmrc`, `.node-version`, `.tool-versions`, `volta` no `package.json`;
- Java: `java.version`, `maven.compiler.release` ou `maven.compiler.source` no `pom.xml`; no Gradle, `toolchain` (`jvmToolchain(21)` no `build.gradle.kts`), `options.release`, `sourceCompatibility`, `targetCompatibility` e o `gradle.properties`;
- Python: `requires-python` no `pyproject.toml`, `.python-version`, `runtime.txt` e o `version` do `.venv/pyvenv.cfg`;
- em todos: a imagem do `FROM` no `Dockerfile`, as imagens do `docker-compose.yml` (o banco costuma estar só ali, como `postgres:17-alpine`) e as versões nos workflows de CI (`.github/workflows`).

Com isso em mãos:

- Se o projeto fixa uma versão que ainda tem suporte, diga isso e não proponha trocar sem motivo. Pode citar a `recommended` como informação. Se a pessoa perguntar se vale subir, isso já é motivo: compare o suporte das duas e proponha testar a nova (em "O que o projeto exige", Java).
- Compare os ciclos como números (`8` é mais antigo que `21`; `3.9` é mais antigo que `3.12`). Se a versão do projeto é mais antiga que `oldestSupported`, avise que ela está sem suporte e pergunte se a pessoa quer planejar a troca.
- Quando vier `newest` sem LTS, diga por que ele não é o indicado: ciclos sem LTS têm suporte mais curto que o da LTS. No Java e no Node, esse suporte dura meses; no .NET, o STS tem 24 meses, então diga a data em vez de "curto".
- Se a versão do projeto já é a `recommended`, diga isso, mesmo que a pessoa tenha pedido para subir.
- A API só traz a data de fim de suporte dos ciclos `recommended` e `newest`. Para a data do ciclo que o projeto usa, mande o link do produto (`url`, no endoflife.date) e não invente a data.
- Se a versão aparece só no CI ou no Dockerfile, e não no manifesto, trate essa como a versão do projeto e diga onde ela está. Você pode oferecer, uma vez, registrar a versão no projeto para quem roda localmente. O `.nvmrc` e o `.python-version` dizem qual versão usar e podem levar a do CI. O `engines` diz quais versões servem: para ele, proponha o intervalo do `node-minimo.js` (em "O que o projeto exige"), que precisa de outra permissão para rodar, e não a versão do CI.
- O `engines` e o `requires-python` são pisos: dizem a versão mais antiga aceita, não a que o projeto usa. Se o piso está sem suporte e a versão em uso (o `.nvmrc`, o `pyvenv.cfg`, o CI) tem, diga as duas coisas.
- Se nada estiver fixado, pergunte antes: "O projeto precisa de uma versão específica de Node? Se não, a indicada hoje é a <ciclo>, LTS, com suporte até <data>." Preencha com o que a API devolver, e só escreva "LTS" se `usesLts` for true (o Python não tem LTS). Numa pergunta sobre a versão mínima, não pergunte isso: a seção "O que o projeto exige" responde.

Trocar a versão da linguagem mexe no CI, no Docker e às vezes em dependências. Liste onde a versão aparece no projeto e só edite com um sim.

## O que o projeto exige de verdade

Quando o usuário perguntar qual versão mínima de Node, Java ou Python o projeto precisa, se dá para descer ou subir de versão, ou quais dependências sobram, responda com evidência tirada do próprio projeto. Uma lista de recursos da linguagem que você lembra de cabeça não serve de prova. Os testes rodam na máquina do usuário, sem mandar nada do projeto ao Prumo. A única chamada é a rota de versões, que não envia nada do projeto, para dizer se a versão mínima ainda tem suporte. Se o mínimo cai num ciclo sem suporte, mostre o intervalo que funciona e o que começa num ciclo com suporte (`^20.19.0 || >=22.12.0` ou `>=22.12.0`) e deixe a pessoa escolher. Peça permissão antes do teste que compila, baixa uma ferramenta ou uma imagem, ou mexe em `target/` e `build/`. As várias rodadas do mesmo teste, como compilar no 11, depois no 16 e no 21, cabem na mesma permissão.

Uma imagem Docker evita instalar outra versão na máquina. Diga o tamanho na pergunta e, no fim, que dá para tirar com `docker rmi`. No Git Bash, ponha `MSYS_NO_PATHCONV=1` na frente do `docker run`, senão o `/app` vira um caminho do Windows, e monte a pasta com `"$(pwd -W)"` em vez de `"$PWD"`: numa pasta temporária, o `$PWD` pode ser `/tmp/...`, e o Docker monta uma pasta vazia sem dar erro. No PowerShell, use `"${PWD}:/app"`. O que o container cria na pasta do projeto (`node_modules`, `.venv`, `.gradle`) é do Linux e não serve fora dele; diga isso, e apague o que não existia antes. O pnpm 10 bloqueia os scripts de build (`esbuild` e afins), em container ou não. O `pnpm approve-builds` é interativo e não serve para você; liberar um pacote pede `onlyBuiltDependencies` no `package.json` ou no `pnpm-workspace.yaml`, o que é editar arquivo, então só com um sim.

### Node

O `package-lock.json` (versão 2 ou 3) e o `pnpm-lock.yaml` (versão 9, do pnpm 9 e 10) trazem o `engines` de cada pacote instalado. O script `scripts/node-minimo.js`, na pasta desta skill, cruza todos e diz, para cada versão principal do Node, a menor versão que serve ou os pacotes que a bloqueiam. Ele usa o `semver` que vem com o npm e não instala nada:

```bash
node "<pasta da skill>/scripts/node-minimo.js" package-lock.json   # ou pnpm-lock.yaml
```

Quando uma versão serve só a partir de um patch, como "serve a partir da 22.22.2", o script diz quais pacotes exigem esse patch. Ele mostra até 3 pacotes por linha; com `--todos` no fim, mostra a lista inteira. A lista vai até a versão mais nova que algum intervalo cita ou a do Node que roda o script, a que for maior. Acima dela, os intervalos não dizem nada. Se a pergunta for sobre subir de versão, busque a rota de versões (ela não envia nada do projeto) e passe a mais nova do `NODEJS` com `--ate=`, como `--ate=26`, para a lista chegar até ela.

A saída tem duas partes. "Todas as dependências" vale para instalar, testar e fazer o build. "Só as de produção" vale para rodar o código publicado em Node, o que num site estático não acontece, porque quem roda o código é o navegador. Os intervalos podem pular versões: `^22.12.0 || >=24.0.0` não aceita o Node 23.

Para registrar o mínimo no projeto, proponha o intervalo que o script achou (por exemplo `"engines": { "node": "^22.22.2 || ^24.15.0 || >=26" }`). A versão do CI conta como a versão que o projeto usa, mas costuma ser a mais nova e não é o mínimo. Só com um sim.

O `engines` não enxerga o que o código do projeto usa (`fetch` nativo, `node:test`, `require(esm)`). Se a pessoa quiser descer de versão, proponha rodar os testes na versão nova antes de trocar. Com `yarn`, o script não serve, porque o `yarn.lock` não traz o `engines`: leia o `engines` no `package.json` de cada pacote em `node_modules`, inclusive as transitivas, e a versão mínima é a que todos aceitam. Com o Yarn PnP não há `node_modules`; diga que não deu para conferir assim. Num workspace do pnpm, o script soma as dependências de todos os pacotes do workspace; se cada um vai para um lugar diferente, diga isso ao ler a parte de produção.

### Java

Compile o projeto com um `--release` mais baixo. Se compilar, o código e as dependências servem naquela versão; se não, os erros apontam o arquivo e a linha. No Maven (use `./mvnw` se o projeto tiver o wrapper, senão `mvn`):

```bash
./mvnw -DskipTests -Dmaven.compiler.release=17 clean test-compile
```

Sem `-q`, o log mostra a versão que o compilador usou, numa linha como `Compiling 91 source files with javac [debug parameters release 17]`. Confira essa linha antes de concluir qualquer coisa. Esse formato vem do `maven-compiler-plugin` 3.11 em diante; nas versões anteriores a linha não traz o `release`, e o jeito é rodar com `-X` e procurar `--release` nas opções que o Maven passou ao `javac`.

O `clean` é obrigatório: sem ele, o Maven reaproveita as classes já compiladas em `target/` e só recompila o que mudou, e o teste passa sem ter provado nada. Ao terminar, rode o mesmo comando sem o `-Dmaven.compiler.release`, para `target/` voltar ao normal com a versão do pom. Isso faz parte do mesmo teste e não pede outra permissão; diga na pergunta inicial que vai restaurar. Precisa de um JDK igual ou mais novo que a versão do projeto. Se o pom fixa `<release>` ou `<source>` direto na configuração do `maven-compiler-plugin`, a propriedade da linha de comando não vale, e a linha do log mostra isso. Quando o código principal falha, o Maven para ali e o código de teste fica sem conferir; diga isso junto com o resultado.

No Gradle, não precisa editar o `build.gradle`. Um init script na pasta temporária muda o `release` só naquela execução:

```bash
printf 'allprojects { afterEvaluate { tasks.withType(JavaCompile).configureEach { options.release = 17 } } }\n' > "${TMPDIR:-/tmp}/release.gradle"
./gradlew --debug --init-script "${TMPDIR:-/tmp}/release.gradle" clean compileJava compileTestJava 2>&1 | grep -E "Compiler arguments|error:|BUILD"
```

O `afterEvaluate` faz o script valer mesmo quando o `build.gradle` fixa `options.release`; sem ele, o build ganha e o teste passa sem provar nada. O Gradle só mostra os argumentos do `javac` no `--debug`, que é enorme: filtre e confira a linha `Compiler arguments: --release 17`. Num multiprojeto, a linha aparece uma vez por subprojeto. No PowerShell, o wrapper é `.\gradlew.bat`. O `toolchain` continua valendo, então precisa de um JDK da versão do toolchain (a imagem `gradle:jdk21` serve). Ao terminar, rode `./gradlew clean compileJava` sem o init script. O init script vale só para aquela execução: para entregar para um Java mais antigo, o `release` (ou o `toolchain`) precisa mudar no `build.gradle`. Se faltar o JDK do toolchain, o Gradle pode baixar um sozinho; isso também pede permissão.

Compile primeiro na versão que a pessoa quer. Se ela não disser, pergunte qual Java a máquina ou o servidor de destino tem; sem resposta, tente a LTS anterior à do projeto (17 para um projeto em 21). Se falhar, a tabela abaixo diz a versão que cada erro pede. Esses erros não mostram tudo de uma vez: um erro de sintaxe (`record`, `sealed`, text block) para o `javac` antes da checagem de símbolos, e um `getFirst()` que pede o 21 fica escondido. Compile de novo na maior versão que os erros pediram e repita até compilar sem erro. O mínimo é a primeira versão que compila. Se ela não for LTS (o `record` pede o 16), diga também a LTS seguinte (17), que é a que um servidor costuma ter.

Subir de versão pede um JDK da versão nova, e se a máquina não tiver, não instale sem perguntar. Dá para compilar numa imagem do JDK, sem instalar nada, se houver Docker:

```bash
# no Git Bash, no Windows: MSYS_NO_PATHCONV=1 docker run ... -v "$(pwd -W)":... (veja o parágrafo do Docker)
docker run --rm -v "$PWD":/app -w /app eclipse-temurin:25-jdk ./mvnw -B -DskipTests -Dmaven.compiler.release=25 clean test-compile
```

Passe o `-Dmaven.compiler.release` com a versão da imagem. Sem ele, o JDK 25 compila com o `release` do pom e o teste não prova nada; a linha `Compiling ... release 25` do log confirma. A imagem baixa as dependências de novo dentro do container, e no Linux os arquivos de `target/` ficam com o dono `root`; pergunte antes. Para `target/` voltar ao normal, rode o mesmo comando sem o `-Dmaven.compiler.release`, na máquina ou, se o JDK local for mais antigo que a versão do projeto, numa imagem da versão do projeto (`eclipse-temurin:21-jdk`). Outra saída é uma branch com a versão nova no CI. Se o framework aceita a versão, a página de requisitos dele responde (no Spring Boot, "System Requirements" na documentação de cada versão), e o build na versão nova confirma.

O `.jar` precisa de um Java igual ou mais novo que o `release` com que foi compilado. As dependências em escopo `runtime` (`runtimeOnly` no Gradle; drivers de banco, módulos do Flyway) não entram na compilação: se uma delas foi compilada para uma versão mais nova, o build passa e a aplicação falha ao subir com `UnsupportedClassVersionError`. Para confirmar o mínimo de execução, rode os testes, ou suba a aplicação, na versão mínima. Para só rodar, basta o JRE, e com a imagem Docker do projeto a máquina nem precisa de Java.

Erros comuns e a versão que cada um pede:

| Erro | Versão |
|---|---|
| `cannot find symbol` em `getFirst()`, `getLast()`, `reversed()`, `addFirst()` chamados numa `List` | 21 (coleções sequenciais; em `Deque` e `LinkedList` esses métodos já existiam) |
| `newVirtualThreadPerTaskExecutor`, `Thread.ofVirtual`, `switch` com padrão de record | 21 |
| `ExecutorService` em try-with-resources (`not applicable to variable type`) | 19 |
| `sealed`, `permits` | 17 |
| `record`, `instanceof` com variável | 16 |
| text block (`"""`) | 15 |
| `switch` como expressão, com `->` e `yield` | 14 |
| `class file has wrong version 65.0, should be 61.0` | uma dependência foi compilada para uma versão mais nova (55 é o 11, 61 o 17, 65 o 21) |

O compilador não vê a configuração. Procure também opções que dependem da versão, como `spring.threads.virtual.enabled`, que só tem efeito do Java 21 em diante e abaixo disso é ignorada sem aviso.

Mostre ao usuário o que prendeu o projeto na versão, com arquivo e linha, e deixe a decisão com ele. Às vezes são duas chamadas a `getFirst()` que dá para trocar por `get(0)`; às vezes é o próprio framework. Ao descer, confira também a página de requisitos do framework, porque ela dá o piso dele (o Spring Boot 4 pede o Java 17), que o código do projeto não mostra.

### Python

O `requires-python` do `pyproject.toml` é o piso que o projeto declara. A versão em uso é a do ambiente virtual (`version` no `.venv/pyvenv.cfg`). Para ver o que cada pacote instalado exige, rode o Python do ambiente virtual (se o `.venv` foi criado num container Linux, rode dentro do mesmo tipo de container):

```bash
.venv/bin/python -c "import importlib.metadata as m; [print(d.metadata['Name'], d.version, d.metadata.get('Requires-Python')) for d in m.distributions()]"
```

Essa lista não dá o mínimo do projeto. O pip e o uv escolhem versões diferentes para cada Python: num ambiente em 3.13, o `numpy` 2.5.5 pede o 3.12, mas no 3.10 o mesmo projeto instala o `numpy` 2.2.6. Tirar a maior das mínimas desse ambiente dá um número alto demais. Com `uv.lock` ou `poetry.lock`, o lock já traz uma resolução por versão de Python (os `resolution-markers` e os `marker` do `uv.lock`), e é ali que se vê o que cada versão instala. O `Requires-Python` de um pacote também não basta: o `pymilvus` declara `>=3.8`, mas as dependências dele pedem o 3.10.

Para confirmar, instale o projeto na versão que a pessoa quer, numa imagem oficial do Python e num ambiente temporário, sem tocar no `.venv`. Baixar a imagem pede permissão (cerca de 190 MB), e o `pip install` dentro dela baixa o uv e as dependências do PyPI; no fim, diga que dá para tirar a imagem com `docker rmi`. A pasta do projeto entra só para leitura (`:ro`). Com um `requirements-dev.txt`, instale também esse:

```bash
# no Git Bash, no Windows: MSYS_NO_PATHCONV=1 docker run ... -v "$(pwd -W)":... (veja o parágrafo do Docker)
# com uv.lock (o UV_PYTHON prende o uv ao Python da imagem; sem ele, um .python-version faz o uv baixar outro)
docker run --rm -v "$PWD":/proj:ro python:3.10-slim sh -c 'pip install -q uv && cp -r /proj /work && rm -rf /work/.venv && cd /work && UV_PYTHON=/usr/local/bin/python UV_PYTHON_DOWNLOADS=never UV_PROJECT_ENVIRONMENT=/tmp/venv uv sync --frozen && /tmp/venv/bin/python -m pytest -p no:cacheprovider'
# com requirements.txt
docker run --rm -v "$PWD":/proj:ro python:3.10-slim sh -c 'python -m venv /tmp/venv && /tmp/venv/bin/pip install -r /proj/requirements.txt pytest && cd /proj && PYTHONDONTWRITEBYTECODE=1 /tmp/venv/bin/python -m pytest -p no:cacheprovider'
```

No uv, o pytest costuma estar no grupo `dev`, que o `uv sync` instala; se não estiver, acrescente `uv pip install --python /tmp/venv/bin/python pytest` antes de rodar. Se a instalação falhar, a mensagem diz qual pacote não aceita a versão. Sem testes no projeto, troque o `pytest` por um teste de fumaça que importe os módulos principais (`python -c "import app.main"`) e diga que foi só isso. Se falhar na versão baixa, rode o mesmo teste na versão atual antes de concluir: o erro pode não ter nada a ver com a versão.

### Dependências que sobram

- npm: `npx --yes knip --include dependencies,devDependencies,unlisted` lista as dependências declaradas que o código não importa, inclusive as de desenvolvimento, e as que ele importa sem declarar. Baixa o `knip` na primeira vez, então pergunte antes. Código 0 quer dizer que não sobrou nada; dependendo do terminal, vem junto uma mensagem de sucesso ou saída nenhuma.
- Maven: `./mvnw dependency:analyze` compila o projeto e os testes antes de analisar, então pergunte antes. Num projeto Spring Boot ele gera falso positivo em quase tudo: os starters (inclusive os `-test`), os drivers de banco em `runtime`, os módulos do Flyway, os registros de métricas e o que é carregado por configuração automática aparecem como "Unused declared", e nenhum deles pode sair. O que costuma sobrar de verdade é um módulo de teste que o gerador do projeto incluiu e que nenhum teste importa, como o `testcontainers-junit-jupiter` quando o container sobe por `@ServiceConnection`. O "Used undeclared" lista dependências transitivas que o código usa direto; declarar cada uma é opcional. "Non-test scoped test only" aponta dependências fora do escopo de teste que só os testes usam, e costuma ser uma transitiva. Avisos 401 de repositórios de terceiros no log são ruído. Rode o `dependency:analyze` com `target/` no estado normal: logo depois de uma compilação com `--release` mais baixo que falhou, ele analisa classes que faltam.
- Gradle: não há comando próprio. Procure o pacote de cada dependência nos imports (`org.apache.commons.lang3` para o `commons-lang3`). Para confirmar, o plugin `com.autonomousapps.dependency-analysis` tem a tarefa `buildHealth`, mas pede editar o bloco `plugins` e baixar o plugin: só com um sim, desfazendo depois, e numa versão compatível com o Gradle do projeto (veja a página do plugin).
- Python: `deptry .` faz a mesma conferência a partir dos imports. Ele precisa das dependências do projeto instaladas para saber qual pacote dá qual módulo, e instalar o `deptry` com `pip` no `.venv` muda o ambiente do projeto. Pergunte antes e rode num ambiente temporário com as dependências e o `deptry`, como no teste de versão acima. `DEP002` é dependência declarada e não usada; código 0 quer dizer que não sobrou nada, e 1 que achou algo. Ao propor tirar uma, lembre que ela pode estar no `pyproject.toml`, no `requirements.txt` e no lock ao mesmo tempo.

Antes de propor tirar uma dependência, procure o nome dela nos imports, na configuração (`application.yml`, `vite.config.ts` e afins) e nos scripts do `package.json`. Proponha uma de cada vez, rode os testes depois e pergunte antes de editar o manifesto.

## Como apresentar

A resposta segue sempre o mesmo molde, para a pessoa achar cada coisa no mesmo lugar. Use só markdown simples: título, tabela, lista e negrito. Nada de emoji, porque alguns terminais mostram um quadrado no lugar. Os rótulos abaixo estão em português; traduza-os quando a pessoa escrever em outro idioma, como manda o começo desta skill.

1. Um título com a contagem por gravidade, como `## Prumo: 1 urgente, 1 alta, 3 atrasos`. Se nada bateu: `## Prumo: nada encontrado`.
2. Uma linha dizendo de onde vêm os dados e de quando (`updatedAt` ou `analyzedAt`). A verificação de pacotes não traz data, porque consulta os registros na hora: escreva que ela foi feita agora.
3. Uma tabela com uma linha por dependência (ou por versão de linguagem, framework ou banco), com as colunas `#`, `Gravidade`, `O quê`, `Onde` e `Correção`. Uma dependência com várias vulnerabilidades e atraso fica numa linha só, com a gravidade da pior delas e, na correção, a versão que resolve todas. As linhas vão nesta ordem, que é a da seção de saúde:
   - Urgente: pacote malicioso ou versão sequestrada instalada no projeto, venha dos alertas ou da verificação de pacotes;
   - Alta: vulnerabilidade `CRITICAL` ou `HIGH`;
   - Aviso: linguagem, framework, banco ou dependência sem suporte;
   - Média: vulnerabilidade `MEDIUM`;
   - Baixa: vulnerabilidade `LOW` ou `UNKNOWN`;
   - Atraso: `MAJOR`, depois `MINOR`, depois `PATCH`, e por último `update: NONE` com `latestVersion` maior, que se resolve com `npm update <nome>`.

   A gravidade não muda quando o projeto não usa a parte afetada; a seção do achado diz isso, e a proposta pode esperar os outros itens.
4. Uma seção `### N. <título>` para cada linha, com o mesmo número da tabela. Cada uma diz o que é e por que importa, a prova (a versão instalada, a faixa afetada conferida pelo script, o arquivo e a linha que usam a parte afetada), a proposta e o link da fonte (`url`). Não repita o JSON. Só as linhas de atraso `MINOR`, `PATCH` e `update: NONE` podem ficar sem seção, e elas vêm por último, então a numeração das seções não pula.
5. `**Conferido sem problema:**` numa linha, com o que foi olhado e não bateu: um nome que está num alerta mas com a versão fora da faixa, e quantos alertas ou pacotes foram conferidos.
6. `**Fora do alcance:**` com o que a consulta não cobre, os serviços que não responderam (`unavailable`, `complete: false`) e o que ficou sem conferir. Um `COMPROMISED_VERSIONS` que traz só o ID do registro entra aqui, com o link do osv.dev e o aviso de que a versão instalada precisa ser conferida lá. Não preencha essas lacunas com suposição.
7. `**O que eu faço?**` no fim, com uma lista numerada. Cada item é uma ação, com o comando que vai rodar ou o arquivo que vai mudar, ou uma pergunta (era esse o nome? instalar mesmo assim? planejar a troca?). A pessoa responde pelos números ("1 e 3"), e nada roda sem essa resposta.

Um bloco sem conteúdo (5, 6 ou 7) sai da resposta. As perguntas que as outras seções mandam fazer depois da consulta vão para a lista do item 7. Os pedidos de permissão para rodar algo, como enviar o manifesto, baixar uma imagem, compilar ou resolver a árvore do Gradle ou do Maven, vêm antes do comando, numa mensagem própria, e não seguem este molde.

Antes de instalar um pacote, a tabela muda para `#`, `Pacote`, `Veredito`, `Sinais` e `O que fazer`, e o veredito vai em português: Estabelecido, Não existe, Malicioso, Suspeito, Não conferido. Sem sinais, a célula diz "nenhum". O título conta os pacotes que pedem atenção, como `## Prumo: 1 não existe, 1 suspeito, 1 com sinais`; um Estabelecido com sinais (`DEPRECATED`, `INSTALL_SCRIPTS`, `NO_REPOSITORY`) conta como "com sinais". A seção de cada pacote só aparece para quem não for Estabelecido sem sinais. Quando todos são Estabelecidos sem sinais, o título é `## Prumo: tudo estabelecido`, e a instalação roda logo, porque foi a pessoa quem pediu (em "Antes de instalar um pacote"); a resposta diz o que foi instalado, em vez da lista do fim.

Uma pergunta de resposta única, como qual Node usar ou qual o Java mínimo, dispensa a tabela. O título diz o assunto (`## Prumo: Node mínimo do projeto`), e depois vêm a linha dos dados, a resposta com a prova e a lista do fim, se houver o que fazer.
