# Prumo

Verificador de saúde de dependências. Recebe o manifesto de um projeto e mostra quais dependências estão atrasadas, vulneráveis ou sem suporte.

## Linguagem

### Entrada

**Manifesto**:
Arquivo que declara as dependências de um projeto: `pom.xml` no Maven ou `package.json` no npm.
_Evitar_: arquivo de build, descritor

**Ecossistema**:
Registro de pacotes a que um **Manifesto** pertence: Maven ou npm. Na API, vai no campo `type`.
_Evitar_: linguagem, plataforma

### Dependências

**Dependência**:
Pacote declarado num **Manifesto**, identificado pela **Coordenada**.
_Evitar_: biblioteca, lib, pacote (quando se fala do que está no manifesto)

**Coordenada**:
Identificador de uma **Dependência** dentro do **Ecossistema**: `groupId:artifactId` no Maven, nome completo do pacote no npm (`@types/node`).
_Evitar_: id, nome completo

**Grupo**:
Primeira parte da **Coordenada**: o `groupId` no Maven ou o prefixo com `@` no npm (`@types`).
_Evitar_: escopo (no sentido do npm), namespace, organização

**Escopo**:
Em que fase a **Dependência** é usada: `compile`, `test`, `managed` ou `import` no Maven; `runtime` ou `dev` no npm.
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
