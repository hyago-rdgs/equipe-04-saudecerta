package br.edu.ifpa.saudecerta.auditoria.adaptador.persistencia;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.edu.ifpa.saudecerta.auditoria.aplicacao.CaixaDeSaida;
import br.edu.ifpa.saudecerta.auditoria.dominio.EventoPendente;

/** Adaptador de saida: a caixa de saida como tabela JPA no banco do monolito. */
@Component
public class CaixaDeSaidaJpa implements CaixaDeSaida {

    private final EventoPendenteJpaRepository repositorio;

    public CaixaDeSaidaJpa(EventoPendenteJpaRepository repositorio) {
        this.repositorio = repositorio;
    }

    /** Sem @Transactional proprio: participa da transacao aberta pelo caso de uso (MANDATORY ou REQUIRES_NEW). */
    @Override
    public void guardar(EventoPendente evento) {
        repositorio.save(EventoPendenteJpa.de(evento));
    }

    @Override
    @Transactional(readOnly = true)
    public List<EventoPendente> prontosParaEntrega(LocalDateTime agora, int limite) {
        return repositorio.findByProximaTentativaEmLessThanEqualOrderByIdAsc(agora, PageRequest.of(0, limite))
                .stream().map(EventoPendenteJpa::paraDominio).toList();
    }

    @Override
    @Transactional
    public void reagendar(List<EventoPendente> eventos) {
        for (EventoPendente evento : eventos) {
            repositorio.findById(evento.id()).ifPresent(linha -> linha.reagendar(evento));
        }
    }

    @Override
    @Transactional
    public void remover(List<EventoPendente> entregues) {
        repositorio.deleteAllByIdInBatch(entregues.stream().map(EventoPendente::id).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public long contarPendentes() {
        return repositorio.count();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<LocalDateTime> ocorrenciaMaisAntiga() {
        return Optional.ofNullable(repositorio.ocorrenciaMaisAntiga());
    }
}
