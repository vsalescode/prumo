# IP do cliente pelo cabeçalho da borda

O limite de análises conta por IP, e o IP vem do Tomcat (`RemoteIpValve`), que só aceita o cabeçalho de quem está na rede interna. O cabeçalho é configurável pela variável `CLIENT_IP_HEADER`: o padrão é `X-Forwarded-For`, e atrás da Cloudflare usamos `CF-Connecting-IP`.

O motivo apareceu em produção, onde o limite não barrava ninguém. A requisição passa pela Cloudflare e por um balanceador interno antes de chegar ao Tomcat, e o `X-Forwarded-For` chega assim: `cliente, IP da Cloudflare, 10.x.x.x`. O Tomcat lê da direita para a esquerda, pula o que é rede interna e para no primeiro IP público, que é o da Cloudflare. Como a Cloudflare atende cada requisição de um servidor diferente, cada análise caía num balde novo.

Testamos no próprio deploy, com cabeçalhos falsos: um `X-Forwarded-For` forjado entra no começo da lista, um `True-Client-IP` forjado é trocado pela Cloudflare pelo IP real, e um `CF-Connecting-IP` forjado é recusado com 403 antes de chegar à API. O `CF-Connecting-IP` sempre trouxe o IP real. O `ClientIpBehindEdgeTest` reproduz o cenário com o Tomcat de verdade.

## Opções consideradas

- Ensinar ao Tomcat as faixas de IP da Cloudflare como proxies confiáveis: funcionaria com o `X-Forwarded-For`, mas a lista muda de tempos em tempos e teria que ser mantida à mão.
- Ler o cabeçalho direto no filtro do limite: duplicaria a regra de confiança que o Tomcat já aplica, e o resto da aplicação continuaria vendo o IP da borda.
