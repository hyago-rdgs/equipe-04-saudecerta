package br.edu.ifpa.saudecerta.auditoria.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import br.edu.ifpa.saudecerta.auditoria.api.EventoDeAuditoria;

class EventoPendenteTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 1, 10, 0);
    private static final PoliticaDeNovasTentativas POLITICA =
            new PoliticaDeNovasTentativas(Duration.ofSeconds(2), Duration.ofMinutes(5));
    private static final EventoDeAuditoria LEITURA =
            new EventoDeAuditoria("ana", "PROFISSIONAL", "PRONTUARIO_LIDO", "Paciente", 1L, 1L, null);

    @Test
    void novoEventoGuardaAHoraDaOperacaoEEstaProntoNaHora() {
        EventoPendente evento = EventoPendente.novo(LEITURA, AGORA);

        assertThat(evento.ocorridoEm()).isEqualTo(AGORA);
        assertThat(evento.eventoId()).hasSize(36);
        assertThat(evento.tentativas()).isZero();
        assertThat(evento.prontoParaEntregaEm(AGORA)).isTrue();
    }

    @Test
    void cadaEventoTemIdentidadePropriaParaODestinoDescartarRepetidos() {
        assertThat(EventoPendente.novo(LEITURA, AGORA).eventoId())
                .isNotEqualTo(EventoPendente.novo(LEITURA, AGORA).eventoId());
    }

    @Test
    void falhaAgendaAProximaTentativaSemAlterarAHoraDaOperacao() {
        EventoPendente evento = EventoPendente.novo(LEITURA, AGORA);
        LocalDateTime falhou = AGORA.plusSeconds(1);

        evento.registrarFalha(falhou, POLITICA, "conexão recusada");

        assertThat(evento.tentativas()).isEqualTo(1);
        assertThat(evento.proximaTentativaEm()).isEqualTo(falhou.plusSeconds(2));
        assertThat(evento.prontoParaEntregaEm(falhou.plusSeconds(1))).isFalse();
        assertThat(evento.prontoParaEntregaEm(falhou.plusSeconds(2))).isTrue();
        assertThat(evento.ocorridoEm()).isEqualTo(AGORA);
        assertThat(evento.ultimoErro()).isEqualTo("conexão recusada");
    }

    @Test
    void motivoMuitoLongoETruncado() {
        EventoPendente evento = EventoPendente.novo(LEITURA, AGORA);
        evento.registrarFalha(AGORA, POLITICA, "x".repeat(500));
        assertThat(evento.ultimoErro()).hasSize(200);
    }

    @Test
    void eventoSemAcaoNaoEntraNaCaixa() {
        assertThatThrownBy(() -> EventoPendente.novo(new EventoDeAuditoria("ana", null, null, null, null, null, null), AGORA))
                .isInstanceOf(NullPointerException.class);
    }
}
