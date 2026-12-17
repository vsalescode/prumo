# npm sem lockfile: vale a versão mínima do intervalo

O Prumo recebe só o `package.json`, então não sabe qual versão está instalada. A **Versão resolvida** é a menor que o intervalo aceita (`^1.6.0` resolve para `1.6.0`), e as **Vulnerabilidades** são procuradas nela, que é o pior caso. Quando a versão corrigida já cabe no intervalo, a vulnerabilidade aparece no **Relatório** como **Correção no intervalo** e não desconta da **Nota de saúde**, porque um `npm update` resolve sem mexer no arquivo. Pelo mesmo motivo, não há **Atraso** quando o intervalo já aceita a **Versão mais recente**.

## Opções consideradas

- Procurar vulnerabilidades na maior versão que o intervalo aceita: esconderia falhas reais de quem tem um lockfile antigo, que é o caso comum de um projeto em produção.
- Contar todas as vulnerabilidades da versão mínima na nota: um `axios` com `^1.6.0` saía com dezenas de vulnerabilidades e nota zero, mesmo com a correção a um `npm update` de distância.
