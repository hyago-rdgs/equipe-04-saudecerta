package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import br.edu.ifpa.saudecerta.auditoria.api.EventoDeAuditoria;
import br.edu.ifpa.saudecerta.auditoria.dominio.EventoPendente;

/**
 * Um registro da trilha, como trafega entre o monolito e o destino (local ou servico).
 * Os nomes dos campos sao o contrato JSON com o servico de auditoria e com a tela.
 * O formato da data (ISO-8601, texto) e fixado aqui, e nao na configuracao do Jackson
 * de quem monta o cliente: o contrato nao pode mudar por acidente.
 */
public record RegistroDaTrilha(String eventoId, @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDateTime quando,
        String usuario, String perfil, String acao, String recurso, Long recursoId, Long pacienteId, String detalhe) {

    public static RegistroDaTrilha de(EventoPendente pendente) {
        return de(pendente.eventoId(), pendente.ocorridoEm(), pendente.evento());
    }

    public static RegistroDaTrilha de(String eventoId, LocalDateTime quando, EventoDeAuditoria e) {
        return new RegistroDaTrilha(eventoId, quando, limitar(e.usuario(), 60), e.perfil(), e.acao(), e.recurso(),
                e.recursoId(), e.pacienteId(), limitar(e.detalhe(), 300));
    }

    private static String limitar(String texto, int tamanho) {
        return texto == null || texto.length() <= tamanho ? texto : texto.substring(0, tamanho);
    }
}
