package dev.prumo.check;

import java.util.List;

/**
 * Resultado da verificação de um pacote.
 *
 * @param name        nome como foi pedido
 * @param verdict     a resposta curta
 * @param signals     o que pesou no veredito e as observações, na ordem em que foram achados
 * @param suggestion  nome popular parecido, para o "você quis dizer" de um pacote que não existe, ou {@code null}
 * @param unavailable serviços que não responderam, pelo nome de exibição; vazio quando todos responderam
 */
public record PackageCheck(String name, Verdict verdict, List<RiskSignal> signals, String suggestion,
                           List<String> unavailable) {

    public PackageCheck {
        signals = List.copyOf(signals);
        unavailable = List.copyOf(unavailable);
    }
}
