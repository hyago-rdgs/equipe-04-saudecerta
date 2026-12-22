package br.edu.ifpa.saudecerta.auditoria.adaptador.remoto;

import java.util.List;
import java.util.Optional;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import br.edu.ifpa.saudecerta.auditoria.aplicacao.RegistroDaTrilha;
import br.edu.ifpa.saudecerta.auditoria.aplicacao.TrilhaDeAuditoria;
import br.edu.ifpa.saudecerta.auditoria.aplicacao.TrilhaIndisponivelException;

/**
 * Destino {@code remoto}: o servico de auditoria, falando REST (PF-1, ADR 0013).
 *
 * E um CLIENTE HTTP da mesma porta que a {@code TrilhaLocal} implementa. Nenhum
 * modulo que audita (agenda, prontuario, cadastro, seguranca) mudou uma linha
 * para a auditoria virar outro processo.
 *
 * Toda falha de comunicacao (conexao recusada, timeout, 5xx, chave recusada) vira
 * {@link TrilhaIndisponivelException}: para a escrita, o despachante reagenda; para
 * a leitura, a API responde 503 imediatamente.
 */
public class TrilhaRemota implements TrilhaDeAuditoria {

    private static final ParameterizedTypeReference<List<RegistroDaTrilha>> LISTA = new ParameterizedTypeReference<>() {
    };

    private final RestClient cliente;
    private final String url;

    public TrilhaRemota(RestClient cliente, String url) {
        this.cliente = cliente;
        this.url = url;
    }

    @Override
    public void entregar(List<RegistroDaTrilha> registros) {
        try {
            cliente.post().uri("/api/eventos").body(registros).retrieve().toBodilessEntity();
        } catch (RestClientException falha) {
            throw indisponivel("receber eventos", falha);
        }
    }

    @Override
    public List<RegistroDaTrilha> consultar(Long pacienteId) {
        try {
            return cliente.get()
                    .uri(uri -> uri.path("/api/registros").queryParamIfPresent("pacienteId",
                            Optional.ofNullable(pacienteId)).build())
                    .retrieve().body(LISTA);
        } catch (RestClientException falha) {
            throw indisponivel("consultar a trilha", falha);
        }
    }

    @Override
    public String descricao() {
        return "serviço de auditoria em " + url;
    }

    private TrilhaIndisponivelException indisponivel(String operacao, RestClientException falha) {
        String motivo = falha instanceof RestClientResponseException resposta
                ? "respondeu " + resposta.getStatusCode().value()
                : "não respondeu (" + falha.getClass().getSimpleName() + ")";
        return new TrilhaIndisponivelException(
                "O serviço de auditoria " + motivo + " ao " + operacao + ". Tente novamente em instantes.", falha);
    }
}
