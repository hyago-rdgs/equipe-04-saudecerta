package br.edu.ifpa.servicoauditoria.aplicacao;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.ifpa.servicoauditoria.modelo.Encadeamento;
import br.edu.ifpa.servicoauditoria.modelo.Registro;
import br.edu.ifpa.servicoauditoria.persistencia.RegistroRepository;

/**
 * Casos de uso do servico: receber eventos, consultar a trilha e verificar a integridade.
 */
@Service
public class TrilhaService {

    private final RegistroRepository registros;
    private final Clock relogio;

    public TrilhaService(RegistroRepository registros, Clock relogio) {
        this.registros = registros;
        this.relogio = relogio;
    }

    /**
     * Grava um lote. IDEMPOTENTE: eventos cujo eventoId ja esta na trilha sao ignorados,
     * porque o monolito entrega "pelo menos uma vez" e pode reenviar apos uma falha.
     *
     * {@code synchronized}: o encadeamento de hashes exige uma gravacao por vez. Com um
     * unico remetente (o despachante do monolito, que ja envia um lote por vez) isso nao
     * custa vazao; com varias instancias do servico, a corrente teria de ser por particao.
     */
    @Transactional
    public synchronized ResultadoDoRecebimento receber(List<NovoRegistro> lote) {
        Set<String> jaGravados = new HashSet<>(
                registros.eventoIdsJaGravados(lote.stream().map(NovoRegistro::eventoId).toList()));
        String anterior = registros.findTopByOrderByIdDesc().map(Registro::getHash).orElse(Encadeamento.ORIGEM);
        LocalDateTime agora = LocalDateTime.now(relogio).truncatedTo(ChronoUnit.MILLIS);
        int aceitos = 0;
        for (NovoRegistro novo : lote) {
            if (!jaGravados.add(novo.eventoId())) {
                continue;
            }
            Registro registro = registros.save(new Registro(novo.eventoId(), novo.quando().truncatedTo(ChronoUnit.MILLIS),
                    agora, novo.usuario(), novo.perfil(), novo.acao(), novo.recurso(), novo.recursoId(),
                    novo.pacienteId(), novo.detalhe(), anterior));
            anterior = registro.getHash();
            aceitos++;
        }
        return new ResultadoDoRecebimento(aceitos, lote.size() - aceitos);
    }

    @Transactional(readOnly = true)
    public List<Registro> recentes(Long pacienteId) {
        return pacienteId == null
                ? registros.findTop200ByOrderByIdDesc()
                : registros.findTop200ByPacienteIdOrderByIdDesc(pacienteId);
    }

    /** Percorre a trilha inteira recalculando a corrente de hashes. */
    @Transactional(readOnly = true)
    public Integridade verificarIntegridade() {
        AtomicReference<String> esperado = new AtomicReference<>(Encadeamento.ORIGEM);
        long[] conferidos = {0};
        Long[] primeiroDivergente = {null};
        try (Stream<Registro> todos = registros.findAllByOrderByIdAsc()) {
            todos.forEach(r -> {
                if (primeiroDivergente[0] != null) {
                    return;
                }
                boolean ligadoAoAnterior = r.getHashAnterior().equals(esperado.get());
                boolean conteudoIntacto = r.getHash().equals(r.calcularHash());
                if (!ligadoAoAnterior || !conteudoIntacto) {
                    primeiroDivergente[0] = r.getId();
                    return;
                }
                esperado.set(r.getHash());
                conferidos[0]++;
            });
        }
        return new Integridade(primeiroDivergente[0] == null, conferidos[0], primeiroDivergente[0]);
    }

    public record NovoRegistro(String eventoId, LocalDateTime quando, String usuario, String perfil, String acao,
            String recurso, Long recursoId, Long pacienteId, String detalhe) {
    }

    public record ResultadoDoRecebimento(int aceitos, int repetidos) {
    }

    /**
     * @param registrosConferidos quantos registros, desde o inicio, estao integros
     * @param primeiroDivergente  id do primeiro registro alterado ou fora da corrente (null se integra)
     */
    public record Integridade(boolean integra, long registrosConferidos, Long primeiroDivergente) {
    }
}
