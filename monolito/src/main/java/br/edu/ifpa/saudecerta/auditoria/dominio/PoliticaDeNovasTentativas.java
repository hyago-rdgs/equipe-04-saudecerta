package br.edu.ifpa.saudecerta.auditoria.dominio;

import java.time.Duration;
import java.util.Objects;

/**
 * Quanto esperar antes de tentar entregar de novo um evento de auditoria.
 *
 * Espera exponencial com teto: 1a falha espera a base, a 2a o dobro, a 3a o
 * quadruplo... ate o teto. Nunca desistimos: um evento de auditoria descartado
 * e um acesso ao prontuario sem registro (RNF02). Quem desiste e o operador,
 * olhando a situacao da entrega (GET /api/auditoria/situacao).
 */
public final class PoliticaDeNovasTentativas {

    private final Duration esperaInicial;
    private final Duration esperaMaxima;

    public PoliticaDeNovasTentativas(Duration esperaInicial, Duration esperaMaxima) {
        Objects.requireNonNull(esperaInicial, "esperaInicial");
        Objects.requireNonNull(esperaMaxima, "esperaMaxima");
        if (esperaInicial.isNegative() || esperaInicial.isZero()) {
            throw new IllegalArgumentException("A espera inicial precisa ser positiva.");
        }
        if (esperaMaxima.compareTo(esperaInicial) < 0) {
            throw new IllegalArgumentException("A espera máxima não pode ser menor que a inicial.");
        }
        this.esperaInicial = esperaInicial;
        this.esperaMaxima = esperaMaxima;
    }

    /** Espera depois da n-esima falha consecutiva (n >= 1). */
    public Duration esperaApos(int falhas) {
        if (falhas < 1) {
            throw new IllegalArgumentException("O número de falhas começa em 1.");
        }
        // Limita o expoente para nao estourar o long antes de comparar com o teto.
        int expoente = Math.min(falhas - 1, 30);
        Duration espera = esperaInicial.multipliedBy(1L << expoente);
        return espera.compareTo(esperaMaxima) > 0 ? esperaMaxima : espera;
    }

    public Duration esperaInicial() { return esperaInicial; }
    public Duration esperaMaxima() { return esperaMaxima; }
}
