package br.edu.ifpa.saudecerta.auditoria.adaptador.persistencia;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RegistroDeAuditoriaJpaRepository extends JpaRepository<RegistroDeAuditoriaJpa, Long> {

    List<RegistroDeAuditoriaJpa> findTop200ByOrderByIdDesc();

    List<RegistroDeAuditoriaJpa> findTop200ByPacienteIdOrderByIdDesc(Long pacienteId);

    @Query("select r.eventoId from RegistroDeAuditoriaJpa r where r.eventoId in :ids")
    List<String> eventoIdsJaGravados(Collection<String> ids);
}
