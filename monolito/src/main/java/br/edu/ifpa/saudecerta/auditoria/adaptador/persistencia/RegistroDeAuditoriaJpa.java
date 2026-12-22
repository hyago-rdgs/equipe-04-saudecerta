package br.edu.ifpa.saudecerta.auditoria.adaptador.persistencia;

import java.time.LocalDateTime;

import br.edu.ifpa.saudecerta.auditoria.aplicacao.RegistroDaTrilha;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Registro da trilha LOCAL (destino {@code local}). Imutavel: nao ha setters nem
 * operacao de alteracao/exclusao. Com o destino {@code remoto}, esta tabela fica
 * vazia e a trilha mora no banco do servico de auditoria.
 */
@Entity
@Table(name = "registro_auditoria")
public class RegistroDeAuditoriaJpa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 36)
    private String eventoId;

    @Column(nullable = false)
    private LocalDateTime quando;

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

    protected RegistroDeAuditoriaJpa() {
    }

    static RegistroDeAuditoriaJpa de(RegistroDaTrilha r) {
        RegistroDeAuditoriaJpa jpa = new RegistroDeAuditoriaJpa();
        jpa.eventoId = r.eventoId();
        jpa.quando = r.quando();
        jpa.usuario = r.usuario();
        jpa.perfil = r.perfil();
        jpa.acao = r.acao();
        jpa.recurso = r.recurso();
        jpa.recursoId = r.recursoId();
        jpa.pacienteId = r.pacienteId();
        jpa.detalhe = r.detalhe();
        return jpa;
    }

    RegistroDaTrilha paraRegistro() {
        return new RegistroDaTrilha(eventoId, quando, usuario, perfil, acao, recurso, recursoId, pacienteId, detalhe);
    }
}
