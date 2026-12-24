package dev.prumo.check;

/** Resposta curta da verificação "esse pacote existe mesmo?". */
public enum Verdict {
    /** O registro não tem o pacote para instalar. */
    NOT_FOUND,
    /** Há registro de malware que vale para o pacote, ou o npm já o tirou do ar por isso. */
    MALICIOUS,
    /** Existe, mas é novo, pouco usado ou teve versões comprometidas: vale conferir antes de instalar. */
    SUSPICIOUS,
    /** Existe há 30 dias ou mais, com uso alto e sem malware conhecido. */
    ESTABLISHED,
    /** Algum serviço não respondeu, e o que chegou não basta para decidir. */
    UNCHECKED
}
