package br.edu.ifpa.saudecerta.auditoria.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class PoliticaDeNovasTentativasTest {

    private final PoliticaDeNovasTentativas politica =
            new PoliticaDeNovasTentativas(Duration.ofSeconds(2), Duration.ofMinutes(5));

    @Test
    void esperaDobraACadaFalhaAteOTeto() {
        assertThat(politica.esperaApos(1)).isEqualTo(Duration.ofSeconds(2));
        assertThat(politica.esperaApos(2)).isEqualTo(Duration.ofSeconds(4));
        assertThat(politica.esperaApos(3)).isEqualTo(Duration.ofSeconds(8));
        assertThat(politica.esperaApos(8)).isEqualTo(Duration.ofSeconds(256));
        assertThat(politica.esperaApos(9)).isEqualTo(Duration.ofMinutes(5));
        assertThat(politica.esperaApos(1_000)).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void recusaConfiguracaoSemSentido() {
        assertThatThrownBy(() -> new PoliticaDeNovasTentativas(Duration.ZERO, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PoliticaDeNovasTentativas(Duration.ofMinutes(2), Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> politica.esperaApos(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
