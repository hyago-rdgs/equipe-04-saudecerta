package br.edu.ifpa.saudecerta.auditoria.adaptador.persistencia;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import br.edu.ifpa.saudecerta.auditoria.aplicacao.RegistroDaTrilha;
import br.edu.ifpa.saudecerta.auditoria.aplicacao.TrilhaDeAuditoria;

/**
 * Destino {@code local} (padrao): a trilha no banco do proprio monolito.
 * Permite rodar o SaudeCerta sozinho, sem o servico de auditoria - e o que os
 * testes e a primeira parte do ROTEIRO fazem.
 */
@Component
@ConditionalOnProperty(name = "saudecerta.auditoria.destino", havingValue = "local", matchIfMissing = true)
public class TrilhaLocal implements TrilhaDeAuditoria {

    private final RegistroDeAuditoriaJpaRepository registros;

    public TrilhaLocal(RegistroDeAuditoriaJpaRepository registros) {
        this.registros = registros;
    }

    @Override
    @Transactional
    public void entregar(List<RegistroDaTrilha> lote) {
        Set<String> jaGravados = new HashSet<>(
                registros.eventoIdsJaGravados(lote.stream().map(RegistroDaTrilha::eventoId).toList()));
        for (RegistroDaTrilha registro : lote) {
            if (jaGravados.add(registro.eventoId())) {
                registros.save(RegistroDeAuditoriaJpa.de(registro));
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<RegistroDaTrilha> consultar(Long pacienteId) {
        var linhas = pacienteId == null
                ? registros.findTop200ByOrderByIdDesc()
                : registros.findTop200ByPacienteIdOrderByIdDesc(pacienteId);
        return linhas.stream().map(RegistroDeAuditoriaJpa::paraRegistro).toList();
    }

    @Override
    public String descricao() {
        return "local (tabela registro_auditoria do monólito)";
    }
}
