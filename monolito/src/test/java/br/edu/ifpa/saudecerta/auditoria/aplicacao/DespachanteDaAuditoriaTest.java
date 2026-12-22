package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import br.edu.ifpa.saudecerta.apoio.CaixaDeSaidaEmMemoria;
import br.edu.ifpa.saudecerta.auditoria.api.EventoDeAuditoria;
import br.edu.ifpa.saudecerta.auditoria.dominio.EventoPendente;
import br.edu.ifpa.saudecerta.auditoria.dominio.PoliticaDeNovasTentativas;

/**
 * O coracao do PF-2 testado sem Spring, sem banco e sem rede: a caixa de saida e
 * a trilha sao dubles das portas, e o relogio e controlado pelo teste.
 */
class DespachanteDaAuditoriaTest {

    private static final ZoneId FUSO = ZoneId.of("America/Belem");
    private static final LocalDateTime INICIO = LocalDateTime.of(2026, 12, 1, 10, 0);

    private final RelogioAjustavel relogio = new RelogioAjustavel(INICIO);
    private final CaixaDeSaidaEmMemoria caixa = new CaixaDeSaidaEmMemoria();
    private final TrilhaDeTeste trilha = new TrilhaDeTeste();
    private final DespachanteDaAuditoria despachante = new DespachanteDaAuditoria(caixa, trilha,
            new PoliticaDeNovasTentativas(Duration.ofSeconds(2), Duration.ofMinutes(5)), relogio, 2);

    @Test
    void entregaEmLotesNaOrdemDeChegadaEEsvaziaACaixa() {
        enfileirar("LOGIN", "PRONTUARIO_LIDO", "CONSULTA_AGENDADA");

        int entregues = despachante.despacharPendentes();

        assertThat(entregues).isEqualTo(3);
        assertThat(trilha.registros.values()).extracting(RegistroDaTrilha::acao)
                .containsExactly("LOGIN", "PRONTUARIO_LIDO", "CONSULTA_AGENDADA");
        assertThat(trilha.chamadas).isEqualTo(2); // lote de 2 + lote de 1
        assertThat(caixa.contarPendentes()).isZero();
    }

    @Test
    void servicoForaDoArNaoPerdeEventoEReagendaComEsperaCrescente() {
        enfileirar("PRONTUARIO_LIDO");
        trilha.foraDoAr = true;

        assertThat(despachante.despacharPendentes()).isZero();
        EventoPendente guardado = caixa.todos().get(0);
        assertThat(guardado.tentativas()).isEqualTo(1);
        assertThat(guardado.proximaTentativaEm()).isEqualTo(INICIO.plusSeconds(2));

        // Antes do prazo, nem tenta (nao martela um servico que esta caindo).
        relogio.avancar(Duration.ofSeconds(1));
        despachante.despacharPendentes();
        assertThat(trilha.chamadas).isEqualTo(1);

        relogio.avancar(Duration.ofSeconds(1));
        despachante.despacharPendentes();
        assertThat(caixa.todos().get(0).tentativas()).isEqualTo(2);
        assertThat(caixa.todos().get(0).proximaTentativaEm()).isEqualTo(INICIO.plusSeconds(2 + 4));

        SituacaoDaEntrega situacao = despachante.situacao("assincrona");
        assertThat(situacao.pendentes()).isEqualTo(1);
        assertThat(situacao.pendenteMaisAntigo()).isEqualTo(INICIO);
        assertThat(situacao.ultimaFalha()).contains("fora do ar");

        // O servico volta: o evento chega com a hora ORIGINAL da operacao.
        trilha.foraDoAr = false;
        relogio.avancar(Duration.ofSeconds(4));
        assertThat(despachante.despacharPendentes()).isEqualTo(1);
        assertThat(trilha.registros.values()).singleElement()
                .satisfies(r -> assertThat(r.quando()).isEqualTo(INICIO));
        assertThat(caixa.contarPendentes()).isZero();
    }

    @Test
    void reentregaDoMesmoEventoNaoDuplicaATrilha() {
        enfileirar("PRONTUARIO_LIDO");
        EventoPendente evento = caixa.todos().get(0);

        // Simula a queda do processo DEPOIS de o destino gravar e ANTES de limpar a caixa.
        trilha.entregar(List.of(RegistroDaTrilha.de(evento)));
        despachante.despacharPendentes();

        assertThat(trilha.registros).hasSize(1);
        assertThat(caixa.contarPendentes()).isZero();
    }

    private void enfileirar(String... acoes) {
        for (String acao : acoes) {
            caixa.guardar(EventoPendente.novo(
                    new EventoDeAuditoria("ana", "PROFISSIONAL", acao, "Paciente", 1L, 1L, null),
                    LocalDateTime.now(relogio)));
        }
    }

    /** Duble da porta TrilhaDeAuditoria: idempotente pelo eventoId, como o servico real. */
    static class TrilhaDeTeste implements TrilhaDeAuditoria {
        final Map<String, RegistroDaTrilha> registros = new LinkedHashMap<>();
        boolean foraDoAr;
        int chamadas;

        @Override
        public void entregar(List<RegistroDaTrilha> lote) {
            chamadas++;
            if (foraDoAr) {
                throw new TrilhaIndisponivelException("serviço fora do ar", null);
            }
            lote.forEach(r -> registros.putIfAbsent(r.eventoId(), r));
        }

        @Override
        public List<RegistroDaTrilha> consultar(Long pacienteId) {
            return new ArrayList<>(registros.values());
        }

        @Override
        public String descricao() {
            return "trilha de teste";
        }
    }

    static class RelogioAjustavel extends Clock {
        private Instant agora;

        RelogioAjustavel(LocalDateTime inicio) {
            this.agora = inicio.atZone(FUSO).toInstant();
        }

        void avancar(Duration tempo) {
            agora = agora.plus(tempo);
        }

        @Override
        public ZoneId getZone() {
            return FUSO;
        }

        @Override
        public Clock withZone(ZoneId zona) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }
}
