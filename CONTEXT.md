# Prumo

Verificador de saúde de dependências. Recebe o manifesto de um projeto e mostra quais dependências estão atrasadas, vulneráveis ou sem suporte. Também lista os **Alertas** mais recentes de npm, Maven e PyPI e faz a **Verificação de pacotes** de uma lista de nomes, antes de instalar.

## Linguagem

### Entrada

**Manifesto**:
Arquivo que declara as dependências de um projeto: `pom.xml` no Maven ou `package.json` no npm.
_Evitar_: arquivo de build, descritor

**Ecossistema**:
Registro de pacotes a que um **Manifesto** pertence: Maven ou npm. Na API, vai no campo `type` da análise e no campo `ecosystem` da **Verificação de pacotes**. As abas de **Alertas** e a **Verificação de pacotes** cobrem também o PyPI, que ainda não tem leitor de manifesto.
_Evitar_: linguagem, plataforma

### Dependências

**Dependência**:
Pacote declarado num **Manifesto**, identificado pela **Coordenada**. No Maven, o `<parent>` também conta como dependência.
_Evitar_: biblioteca, lib, pacote (quando se fala do que está no manifesto)

**Coordenada**:
Identificador de uma **Dependência** dentro do **Ecossistema**: `groupId:artifactId` no Maven, nome completo do pacote no npm (`@types/node`).
_Evitar_: id, nome completo

**Grupo**:
Primeira parte da **Coordenada**: o `groupId` no Maven ou o prefixo com `@` no npm (`@types`).
_Evitar_: escopo (no sentido do npm), namespace, organização

**Escopo**:
Em que fase a **Dependência** é usada: `compile`, `test`, `managed`, `import` ou `parent` no Maven; `runtime` ou `dev` no npm.
_Evitar_: tipo, categoria

### Versões

**Versão declarada**:
A versão que o **Manifesto** traz para uma **Dependência**, com as propriedades do próprio arquivo já substituídas.
_Evitar_: versão atual, versão instalada

**Versão herdada**:
Situação da **Dependência** sem versão no **Manifesto**, porque ela vem do parent ou de um BOM que o Prumo não baixa.
_Evitar_: versão gerenciada, versão implícita

**Versão não resolvida**:
Situação da **Dependência** cuja versão usa uma propriedade `${...}` que não está definida no **Manifesto**.
_Evitar_: versão inválida, versão desconhecida

**Versão resolvida**:
Versão exata usada para comparar e procurar **Vulnerabilidades**. É a **Versão declarada** quando ela é exata; no npm, é a menor versão que o intervalo aceita (`^1.2.3` resolve para `1.2.3`).
_Evitar_: versão instalada, versão efetiva

**Versão mais recente**:
A maior versão estável publicada no registro do **Ecossistema**. No Maven, respeita o sabor da **Versão resolvida** (`-jre` continua `-jre`).
_Evitar_: última versão, latest

**Atraso**:
Distância entre a **Versão resolvida** e a **Versão mais recente**: nenhum, patch, minor ou major. No npm, não há atraso quando o intervalo declarado já aceita a **Versão mais recente**.
_Evitar_: defasagem, desatualização

### Riscos

**Vulnerabilidade**:
Falha de segurança publicada no OSV.dev que afeta a **Versão resolvida** de uma **Dependência**, com gravidade e, quando existe, a versão que corrige.
_Evitar_: CVE (é só um dos identificadores), falha, bug

**Correção no intervalo**:
**Vulnerabilidade** do npm cuja versão corrigida já é aceita pelo intervalo declarado. Um `npm update` resolve, então ela aparece no **Relatório** mas não desconta da **Nota de saúde**.
_Evitar_: falso positivo

**Ciclo de suporte**:
Linha de versões de um produto com data própria de **Fim de suporte**, como Spring Boot 3.3 ou React 18. Vem do endoflife.date.
_Evitar_: release, branch, LTS

**Fim de suporte**:
Data a partir da qual um **Ciclo de suporte** não recebe mais correções.
_Evitar_: EOL (na interface), descontinuação

### Resultado

**Análise**:
Uma execução do Prumo sobre um **Manifesto**: lê as **Dependências**, consulta os serviços externos e produz um **Relatório**.
_Evitar_: scan, verificação

**Relatório**:
Resultado de uma **Análise**: cada **Dependência** com **Atraso**, **Vulnerabilidades** e **Ciclo de suporte**, mais a **Nota de saúde** do projeto. Fica **incompleto** quando algum serviço externo não respondeu a tempo.
_Evitar_: resultado, output

**Nota de saúde**:
Número de 0 a 100 que resume o **Relatório**, com um conceito de A a F. Fica vazia para a **Dependência** sobre a qual não se sabe nada.
_Evitar_: score, pontuação, rating

### Alertas

**Alerta**:
Aviso publicado no GitHub Advisory Database sobre um pacote, sem ligação com um **Manifesto**: um **Pacote comprometido** ou uma vulnerabilidade recente.
_Evitar_: advisory (na interface), notificação

**Pacote comprometido**:
Pacote com **Alerta** de código malicioso. Pode ser uma **Versão sequestrada** ou um **Pacote criado para atacar**. Na interface, a aba que lista os dois se chama Pacotes maliciosos, que é o que um iniciante entende.
_Evitar_: pacote infectado, pacote hackeado

**Versão sequestrada**:
Versão de um pacote que já existia e era usado, trocada por código malicioso. O Prumo trata assim o pacote que estava no registro 90 dias antes do **Alerta** e tinha mais de 3 versões.
_Evitar_: pacote sequestrado (é a versão que foi trocada), supply chain attack

**Pacote criado para atacar**:
Pacote que nasceu malicioso: nome parecido com o de um pacote conhecido, nome inventado ou isca. Na API, `MALICIOUS`.
_Evitar_: typosquat (é só um dos casos), pacote falso


### Qual versão instalar

**Ciclo LTS**:
**Ciclo de suporte** que o próprio projeto promete manter por mais tempo, como o Node 24 ou o Java 25. Só existe nos produtos que marcam ciclos assim; nos outros, nenhum ciclo é LTS.
_Evitar_: versão estável, versão longa

**Versão indicada**:
A versão que a aba Qual versão instalar manda instalar: a última do **Ciclo LTS** mais novo que já saiu e ainda tem suporte ou, no produto sem LTS, a última do ciclo mais novo com suporte.
_Evitar_: versão recomendada pelo projeto (a escolha é do Prumo), versão oficial

### Verificação de pacotes

**Verificação de pacotes**:
Consulta de uma lista de nomes do npm ou do PyPI, antes de instalar, para saber se cada pacote existe e se é confiável. No site, ela fica na aba "Esse pacote existe?". Não lê **Manifesto**: recebe os nomes soltos, como uma IA ou um tutorial os sugeriu. A regra está no [ADR 0012](docs/adr/0012-veredito-da-verificacao-de-pacotes.md).
_Evitar_: análise (é outra coisa), scan

**Veredito**:
Resposta curta da **Verificação de pacotes** para um nome: não existe, malicioso, desconfie, estabelecido ou não deu para conferir. Na API, `NOT_FOUND`, `MALICIOUS`, `SUSPICIOUS`, `ESTABLISHED` e `UNCHECKED`.
_Evitar_: nota, classificação

**Sinal de risco**:
Fato que pesou no **Veredito** ou que vale mostrar junto: pacote novo, pouco uso, malware, pacote trocado pelo marcador de segurança do npm (`0.0.1-security`), versões comprometidas, **Nome parecido**, scripts de instalação, sem repositório, descontinuado.
_Evitar_: alerta (é outra coisa), flag

**Nome parecido**:
Nome a uma ou duas letras de um pacote popular, ou com um escopo inventado na frente de um, como `lodahs` e `@evil/lodash` perto de `lodash`. Só pesa quando o uso do pacote não está comprovado, e vira o "você quis dizer" de um nome que não existe.
_Evitar_: typosquat (é a intenção, não o que o Prumo mede)

**Versões comprometidas**:
Malware registrado só em algumas versões de um pacote que tem uso comprovado e cuja versão de hoje está limpa. É o rastro de uma **Versão sequestrada**: o pacote fica em desconfie, não em malicioso.
_Evitar_: pacote comprometido (o pacote em si não é malicioso)

