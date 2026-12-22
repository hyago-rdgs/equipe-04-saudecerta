package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Casos de uso de leitura da auditoria (RF14) e de operacao da entrega.
 *
 * A leitura vai direto ao destino da trilha. Com o servico remoto fora do ar, ela
 * falha rapido (503) - nao ha "trilha de reserva" para mostrar. Os eventos novos,
 * por outro lado, continuam sendo aceitos na caixa de saida (ADR 0013).
 */
@Service
public class ConsultaDaAuditoria {

    private final TrilhaDeAuditoria trilha;
    private final DespachanteDaAuditoria despachante;
    private final String modoDeEntrega;

    public ConsultaDaAuditoria(TrilhaDeAuditoria trilha, DespachanteDaAuditoria despachante,
            @Value("${saudecerta.auditoria.entrega:assincrona}") String modoDeEntrega) {
        this.trilha = trilha;
        this.despachante = despachante;
        this.modoDeEntrega = modoDeEntrega;
    }

    public List<RegistroDaTrilha> recentes(Long pacienteId) {
        return trilha.consultar(pacienteId);
    }

    public SituacaoDaEntrega situacao() {
        return despachante.situacao(modoDeEntrega);
    }

    /** Forca uma rodada de entrega agora (ex.: logo depois que o servico voltou). */
    public SituacaoDaEntrega despacharAgora() {
        despachante.despacharPendentes();
        return situacao();
    }
}
