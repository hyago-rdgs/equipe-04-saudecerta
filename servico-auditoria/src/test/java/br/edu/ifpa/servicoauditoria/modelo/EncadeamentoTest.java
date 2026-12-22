package br.edu.ifpa.servicoauditoria.modelo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class EncadeamentoTest {

    private static final LocalDateTime QUANDO = LocalDateTime.of(2026, 12, 1, 10, 0);

    @Test
    void mesmoConteudoMesmoHash() {
        assertThat(Encadeamento.hash(Encadeamento.ORIGEM, "a", 1L, null))
                .isEqualTo(Encadeamento.hash(Encadeamento.ORIGEM, "a", 1L, null))
                .hasSize(64);
    }

    @Test
    void qualquerMudancaNoConteudoOuNoAnteriorMudaOHash() {
        String base = Encadeamento.hash(Encadeamento.ORIGEM, "ana", "PRONTUARIO_LIDO");
        assertThat(Encadeamento.hash(Encadeamento.ORIGEM, "ana", "PRONTUARIO_ALTERADO")).isNotEqualTo(base);
        assertThat(Encadeamento.hash("1".repeat(64), "ana", "PRONTUARIO_LIDO")).isNotEqualTo(base);
    }

    @Test
    void registroGuardaOHashDoProprioConteudoLigadoAoAnterior() {
        Registro primeiro = new Registro("e-1", QUANDO, QUANDO, "ana", "PROFISSIONAL", "PRONTUARIO_LIDO", "Paciente",
                1L, 1L, null, Encadeamento.ORIGEM);
        Registro segundo = new Registro("e-2", QUANDO, QUANDO, "ana", "PROFISSIONAL", "PRONTUARIO_LIDO", "Paciente",
                1L, 1L, null, primeiro.getHash());

        assertThat(primeiro.getHash()).isEqualTo(primeiro.calcularHash());
        assertThat(segundo.getHashAnterior()).isEqualTo(primeiro.getHash());
        assertThat(segundo.getHash()).isNotEqualTo(primeiro.getHash());
    }
}
