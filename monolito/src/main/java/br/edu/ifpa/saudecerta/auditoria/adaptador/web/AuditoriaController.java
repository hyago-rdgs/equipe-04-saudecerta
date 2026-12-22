package br.edu.ifpa.saudecerta.auditoria.adaptador.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.edu.ifpa.saudecerta.auditoria.aplicacao.ConsultaDaAuditoria;
import br.edu.ifpa.saudecerta.auditoria.aplicacao.RegistroDaTrilha;
import br.edu.ifpa.saudecerta.auditoria.aplicacao.SituacaoDaEntrega;

/** Somente administracao (SecurityConfig). */
@RestController
@RequestMapping("/api/auditoria")
public class AuditoriaController {

    private final ConsultaDaAuditoria auditoria;

    public AuditoriaController(ConsultaDaAuditoria auditoria) {
        this.auditoria = auditoria;
    }

    /** Ultimos 200 registros; com pacienteId, apenas os que tocam aquele paciente. */
    @GetMapping
    public List<RegistroDaTrilha> listar(@RequestParam(required = false) Long pacienteId) {
        return auditoria.recentes(pacienteId);
    }

    /** Modo de entrega, destino e o que esta parado na caixa de saida. */
    @GetMapping("/situacao")
    public SituacaoDaEntrega situacao() {
        return auditoria.situacao();
    }

    /** Forca uma rodada de entrega agora, sem esperar a proxima varredura. */
    @PostMapping("/despacho")
    public SituacaoDaEntrega despachar() {
        return auditoria.despacharAgora();
    }
}
