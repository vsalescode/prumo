# Versões do Maven pelo maven-metadata.xml

As versões publicadas de um artefato vêm do `maven-metadata.xml` no repositório do Maven Central (`repo1.maven.org`), e o Prumo escolhe a mais recente: ignora alpha, beta, RC, milestone e snapshot e mantém o sabor da versão usada (`-jre` ou `-android`, como na Guava). O `<release>` do próprio arquivo não serve para isso, porque aponta para a última publicada, que pode ser de outro sabor ou um milestone.

## Opções consideradas

- API de busca do Maven Central (`search.maven.org`): devolve a última versão pronta, mas é outro serviço, mais lento que o arquivo estático e com o mesmo problema do `<release>`.
