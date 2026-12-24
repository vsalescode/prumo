package dev.prumo.check;

/**
 * Pacote popular com nome parecido com o pedido, o que costuma ser typosquatting: {@code reqeusts} no lugar de
 * {@code requests}. É um aviso, não uma acusação: o pacote pode ser legítimo e só ter um nome próximo.
 *
 * @param popular nome do pacote popular, como o registro o escreve
 * @param rank    posição dele no ranking de populares (1 é o mais popular)
 */
public record Lookalike(String popular, int rank) {
}
