# Versão indicada pelo endoflife.date, atualizada de hora em hora

A aba Antes de instalar mostra, para 15 linguagens, frameworks e bancos, qual versão instalar hoje. Os ciclos vêm do endoflife.date, o mesmo serviço que a análise já usa para o fim de suporte. A regra é: se o produto marca ciclos LTS, vale o LTS mais novo que já saiu e ainda tem suporte; se não marca, vale o ciclo mais novo com suporte. Um produto que marca LTS, mas fica sem nenhum LTS com suporte, também recebe o ciclo mais novo com suporte, e a tela avisa que a indicada não é LTS: deixar a pessoa sem resposta seria pior. A versão indicada é a última publicada desse ciclo. A tabela também mostra o ciclo mais novo, quando não é o indicado, e o mais antigo que ainda tem suporte, para quem já está numa versão anterior saber se precisa sair dela.

Quem começa costuma instalar a versão que aparece no tutorial ou que uma IA sugeriu, e as duas fontes ficam velhas rápido. Por isso o LTS ganha do mais novo: o Java 27 já saiu, mas o 25 é o que vai receber correção por mais tempo, e é o que um iniciante deve pôr na máquina.

Um ciclo conta como sem suporte quando o endoflife.date diz que acabou. Também conta assim quando o produto não anuncia fim, mas o suporte ativo já acabou: a data dele passou ou o campo vem como `false`. Esse segundo caso existe por causa do React: o endoflife.date marca todo ciclo dele como não encerrado, e sem essa regra a aba diria que o React 15 ainda tem suporte. Um ciclo que só vira LTS numa data futura não conta como LTS antes dela.

Os dados seguem o padrão das abas de alertas ([ADR 0009](0009-alertas-pelo-github-advisory-em-memoria.md)). Uma tarefa agendada busca os 15 produtos ao subir e a cada hora, monta a cópia inteira e só então troca a anterior, e a requisição só lê essa cópia. A tarefa vai direto ao endoflife.date, sem passar pelo cache de 6 horas da análise, e usa um circuit breaker próprio, para uma atualização com falhas não suspender a análise.

Cada produto guarda a hora da própria consulta, e o `updatedAt` da resposta é a mais antiga delas. Se a consulta de um produto falha, ele fica com a versão anterior e, depois de duas atualizações perdidas, aparece num aviso de atraso. Uma falha só não marca o painel como incompleto, porque oscilações de minutos no endoflife.date acenderiam o aviso à toa; é a mesma tolerância das abas de alertas, e o `updatedAt` já mostra a idade. Se o endoflife.date responde que o produto não existe ou não tem mais ciclo com suporte, a versão anterior sai do painel, porque deixou de valer. Nos dois casos a resposta sai marcada como incompleta. Antes da primeira carga, a rota responde 503 com `Retry-After`.

## Opções consideradas

- Ler pelo cache de 6 horas que a análise já tem para o endoflife.date: uma versão nova levaria até 6 horas para aparecer, e o horário de atualização mostrado na tela não diria a idade real do dado. Ir direto ao serviço custa 15 chamadas por hora.
- Indicar sempre o ciclo mais novo: é o que muitos sites de download fazem, mas põe o iniciante numa versão que perde o suporte em meses quando o produto tem LTS.
- Manter uma lista própria de versões indicadas: daria para escolher caso a caso, mas alguém teria de atualizar a lista a cada lançamento, e ela ficaria velha como os tutoriais.
