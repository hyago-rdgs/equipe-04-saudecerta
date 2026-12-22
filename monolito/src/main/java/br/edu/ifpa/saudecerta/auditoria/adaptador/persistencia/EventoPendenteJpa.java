package br.edu.ifpa.saudecerta.auditoria.adaptador.persistencia;

import java.time.LocalDateTime;

import br.edu.ifpa.saudecerta.auditoria.api.EventoDeAuditoria;
import br.edu.ifpa.saudecerta.auditoria.dominio.EventoPendente;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** Linha da caixa de saida. Mesmo banco (e mesma transacao) das operacoes de negocio. */
@Entity
@Table(name = "auditoria_caixa_de_saida",
        indexes = @Index(name = "ix_caixa_proxima_tentativa", columnList = "proximaTentativaEm"))
public class EventoPendenteJpa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 36)
    private String eventoId;

    @Column(nullable = false)
    private LocalDateTime ocorridoEm;

    @Column(length = 60)
    private String usuario;

    @Column(length = 20)
    private String perfil;

    @Column(nullable = false, length = 40)
    private String acao;

    @Column(length = 40)
    private String recurso;

    private Long recursoId;

    private Long pacienteId;

    @Column(length = 300)
    private String detalhe;

    private int tentativas;

    @Column(nullable = false)
    private LocalDateTime proximaTentativaEm;

    @Column(length = 200)
    private String ultimoErro;

    protected EventoPendenteJpa() {
    }

    static EventoPendenteJpa de(EventoPendente p) {
        EventoPendenteJpa jpa = new EventoPendenteJpa();
        jpa.id = p.id();
        jpa.eventoId = p.eventoId();
        jpa.ocorridoEm = p.ocorridoEm();
        EventoDeAuditoria e = p.evento();
        jpa.usuario = limitar(e.usuario(), 60);
        jpa.perfil = e.perfil();
        jpa.acao = e.acao();
        jpa.recurso = e.recurso();
        jpa.recursoId = e.recursoId();
        jpa.pacienteId = e.pacienteId();
        jpa.detalhe = limitar(e.detalhe(), 300);
        jpa.tentativas = p.tentativas();
        jpa.proximaTentativaEm = p.proximaTentativaEm();
        jpa.ultimoErro = p.ultimoErro();
        return jpa;
    }

    EventoPendente paraDominio() {
        return new EventoPendente(id, eventoId, ocorridoEm,
                new EventoDeAuditoria(usuario, perfil, acao, recurso, recursoId, pacienteId, detalhe),
                tentativas, proximaTentativaEm, ultimoErro);
    }

    void reagendar(EventoPendente p) {
        this.tentativas = p.tentativas();
        this.proximaTentativaEm = p.proximaTentativaEm();
        this.ultimoErro = p.ultimoErro();
    }

    private static String limitar(String texto, int tamanho) {
        return texto == null || texto.length() <= tamanho ? texto : texto.substring(0, tamanho);
    }
}
