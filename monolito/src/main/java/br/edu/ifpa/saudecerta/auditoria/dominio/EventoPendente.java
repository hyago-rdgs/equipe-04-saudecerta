package br.edu.ifpa.saudecerta.auditoria.dominio;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import br.edu.ifpa.saudecerta.auditoria.api.EventoDeAuditoria;

/**
 * Um evento de auditoria guardado na CAIXA DE SAIDA (outbox) e ainda nao
 * entregue a trilha (ADR 0012).
 *
 * Regras:
 * - o "quando" e o instante da operacao ({@link #ocorridoEm()}), carimbado ao
 *   enfileirar; a entrega pode acontecer depois, mas a trilha mostra a hora real;
 * - o {@link #eventoId()} e unico e acompanha o evento ate o destino, que o usa
 *   para ignorar entregas repetidas (entrega "pelo menos uma vez" + destino idempotente);
 * - cada falha agenda a proxima tentativa segundo a {@link PoliticaDeNovasTentativas}.
 */
public class EventoPendente {

    private static final int TAMANHO_DO_ERRO = 200;

    private final Long id;
    private final String eventoId;
    private final LocalDateTime ocorridoEm;
    private final EventoDeAuditoria evento;
    private int tentativas;
    private LocalDateTime proximaTentativaEm;
    private String ultimoErro;

    public EventoPendente(Long id, String eventoId, LocalDateTime ocorridoEm, EventoDeAuditoria evento, int tentativas,
            LocalDateTime proximaTentativaEm, String ultimoErro) {
        this.id = id;
        this.eventoId = Objects.requireNonNull(eventoId, "eventoId");
        this.ocorridoEm = Objects.requireNonNull(ocorridoEm, "ocorridoEm");
        this.evento = Objects.requireNonNull(evento, "evento");
        this.tentativas = tentativas;
        this.proximaTentativaEm = Objects.requireNonNull(proximaTentativaEm, "proximaTentativaEm");
        this.ultimoErro = ultimoErro;
    }

    /** Evento recem-ocorrido: pronto para a primeira entrega imediatamente. */
    public static EventoPendente novo(EventoDeAuditoria evento, LocalDateTime agora) {
        Objects.requireNonNull(evento.acao(), "Todo evento de auditoria precisa de uma ação.");
        return new EventoPendente(null, UUID.randomUUID().toString(), agora, evento, 0, agora, null);
    }

    public boolean prontoParaEntregaEm(LocalDateTime agora) {
        return !proximaTentativaEm.isAfter(agora);
    }

    /** A entrega falhou: conta a tentativa e agenda a proxima. */
    public void registrarFalha(LocalDateTime agora, PoliticaDeNovasTentativas politica, String motivo) {
        tentativas++;
        proximaTentativaEm = agora.plus(politica.esperaApos(tentativas));
        ultimoErro = motivo == null || motivo.length() <= TAMANHO_DO_ERRO ? motivo : motivo.substring(0, TAMANHO_DO_ERRO);
    }

    public Long id() { return id; }
    public String eventoId() { return eventoId; }
    public LocalDateTime ocorridoEm() { return ocorridoEm; }
    public EventoDeAuditoria evento() { return evento; }
    public int tentativas() { return tentativas; }
    public LocalDateTime proximaTentativaEm() { return proximaTentativaEm; }
    public String ultimoErro() { return ultimoErro; }
}
