# Veredito da verificação de pacotes pelo registro e pelo OSV

A verificação "esse pacote existe mesmo?" recebe uma lista de nomes do npm ou do PyPI, em geral sugeridos por uma IA ou copiados de um tutorial, e devolve um veredito por nome: não existe, malicioso, desconfie, estabelecido ou não deu para conferir. Para cada nome, o Prumo pergunta ao registro (versão atual, primeira publicação, downloads da semana no npm, descontinuado, scripts de instalação, repositório) e ao OSV.dev, só pelo nome, se há registro de malware em qualquer versão. O nome também é comparado com as listas de pacotes populares que vão empacotadas na API.

Malware é o registro `MAL-` do OpenSSF e o GHSA marcado com CWE-506. O segundo caso existe porque os sequestros antigos, como os do `ua-parser-js`, do `coa` e do `rc`, só estão no OSV como GHSA. Um registro vale para o pacote inteiro quando tem uma faixa sem fim, quando cita a versão que se instala hoje, ou quando o pacote é novo, pouco usado ou já foi tirado do ar. No resto, ele vale só para as versões citadas e o pacote fica em "desconfie" por ter versões comprometidas: é o caso do `pymilvus`, com malware só na 3.0.6. Essa regra existe porque o registro não diz se a lista de versões é tudo o que o pacote tem: o `termtint` lista as três versões que publicou, e o `pymilvus` lista uma entre dezenas.

Os limites vieram de uma medição feita em dezembro de 2026, com 470 pacotes legítimos (as dependências do front do Prumo e a cauda das duas listas de populares) contra os malwares recentes do GitHub. Nenhum pacote legítimo tinha menos de 30 dias, e 97% dos malwares do npm tinham. Menos de 1.000 downloads por semana pegou 80% dos malwares e 7% da cauda do npm, quase sempre pacotes antigos de nicho. Alguns malwares ainda no ar passavam de 1.000 downloads por semana (um tinha 6.773), então a idade pesa mais que os downloads. Por isso:

- Novo: primeira publicação há menos de 30 dias, ou sem data. Basta para "desconfie".
- Pouco uso: no npm, menos de 1.000 downloads na semana, inclusive quando a API de downloads não tem contagem, o que acontece com pacote recém-publicado e com spam. No PyPI, que não informa downloads, estar fora dos 15 mil mais baixados. Também leva a "desconfie": quem colou o nome deve conferir antes de instalar.
- Nome parecido: só entra quando o uso não está comprovado, porque o detector dá alarme falso em 1,4% dos pacotes legítimos do npm e 3,1% dos do PyPI. Um escopo inventado sobre um dos mil nomes mais populares sem escopo, como `@evil/lodash`, também conta.
- Estabelecido: 30 dias ou mais, uso alto e nenhum malware. Scripts de instalação, falta de repositório e descontinuado aparecem como observação e não tiram o pacote daí.

Falha nunca vira veredito. Se um serviço não responde, o pacote sai "não deu para conferir", a não ser que o outro já baste: malware com faixa sem fim, o marcador `0.0.1-security` que o npm põe no lugar do malware, ou o registro sem o pacote, que não instala de qualquer jeito. Pacote que o registro já apagou, mas que o OSV guarda como malware, sai malicioso, para quem colou o nome saber o que era. Uma falha só na API de downloads mantém os outros fatos, e o pacote antigo sem contagem fica em "não deu para conferir". A resposta diz quais serviços não responderam.

Uma verificação aceita até 50 nomes, sem repetidos, e cada IP pode fazer 10 por minuto, com cota separada da análise. Cada nome custa em geral quatro consultas externas no npm e duas no PyPI (fora as repetições de falhas passageiras e as páginas extras do OSV), feitas em paralelo com no máximo oito ao mesmo tempo e um prazo total de 15 segundos. Passado o prazo, a chamada em andamento termina sozinha e alimenta o cache, porque interrompê-la contaria como falha no circuito do serviço. As respostas do OSV e dos manifestos ficam 30 minutos em cache, e não as 6 horas do resto da API, para um sequestro recém-registrado aparecer logo.

## Opções consideradas

- Nome parecido como veredito por si só: daria "desconfie" a 1 em cada 70 pacotes legítimos do npm, e a pessoa aprenderia a ignorar o aviso.
- Só os downloads, sem a idade: deixaria passar o malware que infla os próprios downloads, que nos dados medidos foi uma parte dos que ainda estavam no ar.
- Malware em versões citadas sempre restrito a elas: um pacote novo com todas as versões maliciosas sairia "desconfie" em vez de malicioso.
- Pedir os downloads do PyPI ao pypistats.org: seria mais um serviço externo por nome, e a lista dos 15 mil mais baixados já vem da mesma fonte de dados.
