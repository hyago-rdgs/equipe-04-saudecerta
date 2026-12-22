package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import br.edu.ifpa.saudecerta.auditoria.dominio.EventoPendente;
import br.edu.ifpa.saudecerta.auditoria.dominio.PoliticaDeNovasTentativas;

/**
 * Leva os eventos da caixa de saida ate a trilha (local ou servico remoto),
 * FORA do caminho da requisicao.
 *
 * Garantia: "pelo menos uma vez". Um evento so sai da caixa depois que o destino
 * confirmou o recebimento; se o processo cair no meio, ele e reenviado - e o
 * destino ignora o repetido pelo eventoId.
 *
 * Se o destino estiver fora do ar, o lote inteiro e reagendado segundo a
 * {@link PoliticaDeNovasTentativas} e a rodada termina (nao adianta insistir
 * no proximo lote agora). Nenhuma operacao de negocio espera por isso.
 */
@Service
public class DespachanteDaAuditoria {

    private static final Logger LOG = LoggerFactory.getLogger(DespachanteDaAuditoria.class);
    private static final int RODADAS_MAXIMAS = 50;

    private final CaixaDeSaida caixa;
    private final TrilhaDeAuditoria trilha;
    private final PoliticaDeNovasTentativas politica;
    private final Clock relogio;
    private final int tamanhoDoLote;

    private final AtomicLong entregues = new AtomicLong();
    private volatile LocalDateTime ultimaEntregaEm;
    private volatile LocalDateTime ultimaFalhaEm;
    private volatile String ultimaFalha;

    public DespachanteDaAuditoria(CaixaDeSaida caixa, TrilhaDeAuditoria trilha, PoliticaDeNovasTentativas politica,
            Clock relogio, @Value("${saudecerta.auditoria.despacho.lote:100}") int tamanhoDoLote) {
        this.caixa = caixa;
        this.trilha = trilha;
        this.politica = politica;
        this.relogio = relogio;
        this.tamanhoDoLote = tamanhoDoLote;
    }

    /**
     * Entrega tudo o que estiver vencido. {@code synchronized}: o disparo apos o commit e a
     * varredura periodica podem coincidir; uma rodada por vez evita entregar o mesmo lote duas vezes.
     *
     * @return quantos eventos foram entregues nesta chamada
     */
    public synchronized int despacharPendentes() {
        int total = 0;
        for (int rodada = 0; rodada < RODADAS_MAXIMAS; rodada++) {
            LocalDateTime agora = LocalDateTime.now(relogio);
            List<EventoPendente> lote = caixa.prontosParaEntrega(agora, tamanhoDoLote);
            if (lote.isEmpty()) {
                break;
            }
            try {
                trilha.entregar(lote.stream().map(RegistroDaTrilha::de).toList());
            } catch (TrilhaIndisponivelException falha) {
                lote.forEach(evento -> evento.registrarFalha(agora, politica, falha.getMessage()));
                caixa.reagendar(lote);
                ultimaFalhaEm = agora;
                ultimaFalha = falha.getMessage();
                LOG.warn("Auditoria: {} evento(s) não entregue(s), nova tentativa em {}. Motivo: {}", lote.size(),
                        politica.esperaApos(lote.get(0).tentativas()), falha.getMessage());
                break;
            }
            caixa.remover(lote);
            total += lote.size();
            entregues.addAndGet(lote.size());
            ultimaEntregaEm = agora;
            if (lote.size() < tamanhoDoLote) {
                break;
            }
        }
        return total;
    }

    public SituacaoDaEntrega situacao(String modoDeEntrega) {
        return new SituacaoDaEntrega(modoDeEntrega, trilha.descricao(), caixa.contarPendentes(),
                caixa.ocorrenciaMaisAntiga().orElse(null), entregues.get(), ultimaEntregaEm, ultimaFalhaEm, ultimaFalha);
    }
}
