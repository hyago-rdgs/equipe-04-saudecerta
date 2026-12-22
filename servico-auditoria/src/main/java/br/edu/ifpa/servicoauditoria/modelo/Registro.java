package br.edu.ifpa.servicoauditoria.modelo;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * Um registro da trilha. Imutavel: sem setters, sem alteracao, sem exclusao.
 *
 * Dois instantes: {@code quando} e a hora da operacao no monolito (vem no evento);
 * {@code recebidoEm} e a hora em que chegou aqui. A diferenca entre os dois e a
 * defasagem da entrega assincrona (ADR 0012).
 */
@Entity
@Table(name = "registro", indexes = @Index(name = "ix_registro_paciente", columnList = "pacienteId"))
public class Registro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 36)
    private String eventoId;

    @Column(nullable = false)
    private LocalDateTime quando;

    @Column(nullable = false)
    private LocalDateTime recebidoEm;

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

    @Column(nullable = false, length = 64)
    private String hashAnterior;

    @Column(nullable = false, length = 64)
    private String hash;

    protected Registro() {
    }

    public Registro(String eventoId, LocalDateTime quando, LocalDateTime recebidoEm, String usuario, String perfil,
            String acao, String recurso, Long recursoId, Long pacienteId, String detalhe, String hashAnterior) {
        this.eventoId = eventoId;
        this.quando = quando;
        this.recebidoEm = recebidoEm;
        this.usuario = usuario;
        this.perfil = perfil;
        this.acao = acao;
        this.recurso = recurso;
        this.recursoId = recursoId;
        this.pacienteId = pacienteId;
        this.detalhe = detalhe;
        this.hashAnterior = hashAnterior;
        this.hash = calcularHash();
    }

    /** Recalcula o hash a partir do conteudo atual (usado na verificacao de integridade). */
    public String calcularHash() {
        return Encadeamento.hash(hashAnterior, eventoId, quando, usuario, perfil, acao, recurso, recursoId, pacienteId,
                detalhe);
    }

    public Long getId() { return id; }
    public String getEventoId() { return eventoId; }
    public LocalDateTime getQuando() { return quando; }
    public LocalDateTime getRecebidoEm() { return recebidoEm; }
    public String getUsuario() { return usuario; }
    public String getPerfil() { return perfil; }
    public String getAcao() { return acao; }
    public String getRecurso() { return recurso; }
    public Long getRecursoId() { return recursoId; }
    public Long getPacienteId() { return pacienteId; }
    public String getDetalhe() { return detalhe; }
    public String getHashAnterior() { return hashAnterior; }
    public String getHash() { return hash; }
}
