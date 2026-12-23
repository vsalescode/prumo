# Métricas da API só no teste de carga, com Prometheus e Grafana locais

A API publica métricas pelo Micrometer: latência por rota, chamadas e latência de cada serviço externo, acerto de cada cache, conexões do banco, memória, CPU e o estado de cada circuit breaker (`prumo.circuit.state`, que vale 0 fechado, 1 meio aberto e 2 aberto). Quem lê essas métricas é um Prometheus que sobe junto com o teste de carga, e um Grafana com o painel já montado mostra tudo enquanto o k6 roda. O k6 manda os próprios números para o mesmo Prometheus, então o painel põe lado a lado o que o cliente sentiu e o que aconteceu dentro da API.

O endpoint `/actuator/prometheus` só fica exposto quando a configuração pede, como faz o compose do teste de carga. Na configuração padrão, que é a de produção, o actuator continua expondo só o health. As métricas dizem quais serviços a API consulta, quanto cada um demora e quantas requisições chegam, e não há motivo para deixar isso aberto para qualquer um. O `MetricsEndpointTest` confere os dois lados.

O Grafana sobe sem login, porque é local, e a porta só abre no `127.0.0.1`.

## Opções consideradas

- Prometheus e Grafana ao lado da API em produção: seriam dois serviços a mais disputando uma memória que já é curta (a API chegou a 339 MiB no teste de carga), e o Prometheus precisa de disco persistente para guardar histórico.
- Mandar as métricas de produção para um Grafana hospedado: não roda nada a mais no servidor, mas põe na API um exportador, um token e uma dependência externa. Faz sentido quando houver tráfego de verdade para acompanhar; por enquanto, os logs bastam.
- Integração do Resilience4j com o Micrometer (`resilience4j-micrometer`): publicaria dezenas de métricas por circuito. O painel só precisa saber se o circuito está aberto, e um gauge por serviço no próprio `ResilientCaller` resolve sem dependência nova.
