package br.edu.ifpa.servicoauditoria.persistencia;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import br.edu.ifpa.servicoauditoria.modelo.Registro;

public interface RegistroRepository extends JpaRepository<Registro, Long> {

    List<Registro> findTop200ByOrderByIdDesc();

    List<Registro> findTop200ByPacienteIdOrderByIdDesc(Long pacienteId);

    Optional<Registro> findTopByOrderByIdDesc();

    @Query("select r.eventoId from Registro r where r.eventoId in :ids")
    List<String> eventoIdsJaGravados(Collection<String> ids);

    Stream<Registro> findAllByOrderByIdAsc();
}
