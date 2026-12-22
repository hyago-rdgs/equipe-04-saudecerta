package br.edu.ifpa.servicoauditoria.web;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.edu.ifpa.servicoauditoria.aplicacao.TrilhaService;
import br.edu.ifpa.servicoauditoria.aplicacao.TrilhaService.Integridade;
import br.edu.ifpa.servicoauditoria.aplicacao.TrilhaService.NovoRegistro;
import br.edu.ifpa.servicoauditoria.aplicacao.TrilhaService.ResultadoDoRecebimento;
import br.edu.ifpa.servicoauditoria.modelo.Registro;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * API do servico de auditoria. E o CONTRATO com o monolito - mudar nomes de campos
 * ou caminhos quebra o cliente (TrilhaRemota). Campos novos podem ser acrescentados:
 * os dois lados ignoram o que nao conhecem (leitor tolerante, ADR 0013).
 */
@RestController
@RequestMapping("/api")
public class RegistroController {

    private final TrilhaService trilha;

    public RegistroController(TrilhaService trilha) {
        this.trilha = trilha;
    }

    /** Recebe um lote de eventos. 202: aceitos (os repetidos sao ignorados sem erro). */
    @PostMapping("/eventos")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ResultadoDoRecebimento receber(@RequestBody @NotEmpty @Size(max = 500) List<@Valid EventoRecebido> lote) {
        return trilha.receber(lote.stream().map(EventoRecebido::paraNovoRegistro).toList());
    }

    /** Ultimos 200 registros; com pacienteId, apenas os que tocam aquele paciente. */
    @GetMapping("/registros")
    public List<RegistroResposta> listar(@RequestParam(required = false) Long pacienteId) {
        return trilha.recentes(pacienteId).stream().map(RegistroResposta::de).toList();
    }

    /** Recalcula a corrente de hashes: alguem alterou ou apagou registros direto no banco? */
    @GetMapping("/registros/integridade")
    public Integridade integridade() {
        return trilha.verificarIntegridade();
    }

    public record EventoRecebido(
            @NotBlank @Size(max = 36) String eventoId,
            @NotNull LocalDateTime quando,
            @Size(max = 60) String usuario,
            @Size(max = 20) String perfil,
            @NotBlank @Size(max = 40) String acao,
            @Size(max = 40) String recurso,
            Long recursoId,
            Long pacienteId,
            @Size(max = 300) String detalhe) {

        NovoRegistro paraNovoRegistro() {
            return new NovoRegistro(eventoId, quando, usuario, perfil, acao, recurso, recursoId, pacienteId, detalhe);
        }
    }

    public record RegistroResposta(String eventoId, LocalDateTime quando, LocalDateTime recebidoEm, String usuario,
            String perfil, String acao, String recurso, Long recursoId, Long pacienteId, String detalhe, String hash) {

        static RegistroResposta de(Registro r) {
            return new RegistroResposta(r.getEventoId(), r.getQuando(), r.getRecebidoEm(), r.getUsuario(),
                    r.getPerfil(), r.getAcao(), r.getRecurso(), r.getRecursoId(), r.getPacienteId(), r.getDetalhe(),
                    r.getHash());
        }
    }
}
