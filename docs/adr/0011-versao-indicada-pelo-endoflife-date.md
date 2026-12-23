# Versão indicada pelo endoflife.date, atualizada de hora em hora

A aba Antes de instalar mostra, para 15 linguagens, frameworks e bancos, qual versão instalar hoje. Os ciclos vêm do endoflife.date, o mesmo serviço que a análise já usa para o fim de suporte. A regra é: se o produto marca ciclos LTS, vale o LTS mais novo que já saiu e ainda tem suporte; se não marca, vale o ciclo mais novo com suporte. A versão indicada é a última publicada desse ciclo. A tabela também mostra o ciclo mais novo, quando não é o indicado, e o mais antigo que ainda tem suporte, para quem já está numa versão anterior saber se precisa sair dela.

Quem começa costuma instalar a versão que aparece no tutorial ou que uma IA sugeriu, e as duas fontes ficam velhas rápido. Por isso o LTS ganha do mais novo: o Java 27 já saiu, mas o 25 é o que vai receber correção por mais tempo, e é o que um iniciante deve pôr na máquina.

Um ciclo conta como sem suporte quando o endoflife.date diz que acabou. Também conta assim quando o produto não anuncia fim, mas a data de suporte ativo já passou. Esse segundo caso existe por causa do React: o endoflife.date marca todo ciclo dele como não encerrado, e sem essa regra a aba diria que o React 15 ainda tem suporte. Um ciclo que só vira LTS numa data futura não conta como LTS antes dela.

Os dados seguem o padrão das abas de alertas ([ADR 0009](0009-alertas-pelo-github-advisory-em-memoria.md)). Uma tarefa agendada busca os 15 produtos ao subir e a cada hora e guarda a resposta pronta na memória, e a requisição só lê essa cópia. Se um produto falha, fica a versão anterior dele e a resposta avisa que está incompleta. Antes da primeira carga, a rota responde 503 com `Retry-After`.

## Opções consideradas

- Usar o cache de 6 horas que a análise já tem para o endoflife.date: a primeira visita depois de o cache vencer faria 15 chamadas externas, e uma versão nova levaria até 6 horas para aparecer. A cópia em memória custa 15 chamadas por hora e deixa toda requisição igual.
- Indicar sempre o ciclo mais novo: é o que muitos sites de download fazem, mas põe o iniciante numa versão que perde o suporte em meses quando o produto tem LTS.
- Manter uma lista própria de versões indicadas: daria para escolher caso a caso, mas alguém teria de atualizar a lista a cada lançamento, e ela ficaria velha como os tutoriais.
