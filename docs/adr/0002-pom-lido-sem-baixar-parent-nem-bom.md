# O pom.xml é lido sem baixar parent nem BOM

O Prumo lê só o arquivo colado. Uma dependência sem `<version>`, cuja versão vem do parent ou de um BOM importado, sai como **Versão herdada**; uma propriedade que não está no arquivo sai como **Versão não resolvida**. Montar o modelo completo exigiria baixar POMs remotos a partir de coordenadas escolhidas por quem usa a API, o que deixa a leitura lenta e faz o servidor buscar qualquer artefato que alguém pedir.

## Opções consideradas

- Embutir o Maven Resolver para calcular o modelo efetivo, igual ao `mvn help:effective-pom`: traz dezenas de dependências, e os `<repositories>` declarados no próprio pom.xml fariam a API acessar servidores arbitrários.
