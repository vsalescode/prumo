# Relatório parcial quando um serviço externo falha

A **Análise** roda na própria requisição, com as consultas em paralelo e um prazo total (20 s por padrão). Se o Maven Central, o npm registry, o OSV.dev ou o endoflife.date falhar ou passar do prazo, o **Relatório** sai com o que chegou, marcado como incompleto (`complete: false`) e com um aviso dizendo qual serviço ficou de fora. Cada serviço tem retry de uma tentativa e circuit breaker próprios, então um serviço fora do ar passa a falhar na hora em vez de esperar o timeout a cada análise.

## Opções consideradas

- Responder erro 503 quando qualquer serviço falha: o usuário perderia as versões e o fim de suporte por causa de uma falha só no OSV.dev, por exemplo.
- Análise assíncrona (fila, job e consulta do resultado depois): aguenta melhor manifestos enormes, mas exige guardar o manifesto e criar um fluxo de acompanhamento. Com o cache e o limite de dependências por análise, a resposta síncrona costuma levar poucos segundos.
