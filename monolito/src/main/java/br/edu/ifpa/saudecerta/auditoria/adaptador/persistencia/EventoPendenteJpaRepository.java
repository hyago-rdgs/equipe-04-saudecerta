package br.edu.ifpa.saudecerta.auditoria.adaptador.persistencia;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EventoPendenteJpaRepository extends JpaRepository<EventoPendenteJpa, Long> {

    List<EventoPendenteJpa> findByProximaTentativaEmLessThanEqualOrderByIdAsc(LocalDateTime agora, Pageable pagina);

    @Query("select min(e.ocorridoEm) from EventoPendenteJpa e")
    LocalDateTime ocorrenciaMaisAntiga();
}
