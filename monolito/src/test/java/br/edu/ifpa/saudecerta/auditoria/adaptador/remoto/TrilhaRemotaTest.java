package br.edu.ifpa.saudecerta.auditoria.adaptador.remoto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import br.edu.ifpa.saudecerta.auditoria.adaptador.config.ClienteDoServicoDeAuditoria;
import br.edu.ifpa.saudecerta.auditoria.adaptador.config.ServicoDeAuditoriaPropriedades;
import br.edu.ifpa.saudecerta.auditoria.aplicacao.RegistroDaTrilha;
import br.edu.ifpa.saudecerta.auditoria.aplicacao.TrilhaDeAuditoria;
import br.edu.ifpa.saudecerta.auditoria.aplicacao.TrilhaIndisponivelException;

/**
 * O cliente HTTP do servico de auditoria contra um servidor HTTP de verdade (o do
 * proprio JDK), para exercitar timeouts e erros reais de rede - nao simulados.
 */
class TrilhaRemotaTest {

    private static final RegistroDaTrilha LEITURA = new RegistroDaTrilha("e-1", LocalDateTime.of(2026, 12, 1, 10, 0),
            "ana", "PROFISSIONAL", "PRONTUARIO_LIDO", "Paciente", 1L, 1L, null);

    private HttpServer servidor;

    @AfterEach
    void parar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    @Test
    void enviaOLoteComAChaveEConsultaPorPaciente() throws IOException {
        AtomicReference<String> chave = new AtomicReference<>();
        AtomicReference<String> corpo = new AtomicReference<>();
        AtomicReference<String> consulta = new AtomicReference<>();
        subir(troca -> {
            chave.set(troca.getRequestHeaders().getFirst("X-Api-Key"));
            if ("POST".equals(troca.getRequestMethod())) {
                corpo.set(new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                responder(troca, 202, "{\"aceitos\":1,\"repetidos\":0}");
            } else {
                consulta.set(troca.getRequestURI().toString());
                responder(troca, 200, "[{\"eventoId\":\"e-1\",\"quando\":\"2026-12-01T10:00:00\",\"usuario\":\"ana\","
                        + "\"acao\":\"PRONTUARIO_LIDO\",\"pacienteId\":1}]");
            }
        });
        TrilhaDeAuditoria trilha = trilha(Duration.ofSeconds(2));

        trilha.entregar(List.of(LEITURA));
        List<RegistroDaTrilha> registros = trilha.consultar(1L);

        assertThat(chave.get()).isEqualTo("chave-de-teste");
        assertThat(corpo.get()).contains("\"eventoId\":\"e-1\"", "\"acao\":\"PRONTUARIO_LIDO\"",
                "\"quando\":\"2026-12-01T10:00:00\"");
        assertThat(consulta.get()).isEqualTo("/api/registros?pacienteId=1");
        assertThat(registros).singleElement().satisfies(r -> {
            assertThat(r.usuario()).isEqualTo("ana");
            assertThat(r.quando()).isEqualTo(LEITURA.quando());
        });
    }

    @Test
    void erroDoServicoViraTrilhaIndisponivel() throws IOException {
        subir(troca -> responder(troca, 500, "{}"));

        assertThatThrownBy(() -> trilha(Duration.ofSeconds(2)).entregar(List.of(LEITURA)))
                .isInstanceOf(TrilhaIndisponivelException.class).hasMessageContaining("respondeu 500");
    }

    @Test
    void servicoLentoEstouraOTimeoutEmVezDePrenderAThread() throws IOException {
        subir(troca -> {
            dormir(Duration.ofSeconds(3));
            responder(troca, 202, "{}");
        });
        long inicio = System.nanoTime();

        assertThatThrownBy(() -> trilha(Duration.ofMillis(300)).entregar(List.of(LEITURA)))
                .isInstanceOf(TrilhaIndisponivelException.class).hasMessageContaining("não respondeu");
        assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void servicoForaDoArFalhaRapido() throws IOException {
        int portaFechada;
        try (ServerSocket socket = new ServerSocket(0)) {
            portaFechada = socket.getLocalPort();
        }
        TrilhaDeAuditoria trilha = new ClienteDoServicoDeAuditoria().trilhaRemota(RestClient.builder(),
                new ServicoDeAuditoriaPropriedades("http://localhost:" + portaFechada, "chave-de-teste",
                        Duration.ofMillis(500), Duration.ofSeconds(2)));

        assertThatThrownBy(() -> trilha.consultar(null))
                .isInstanceOf(TrilhaIndisponivelException.class).hasMessageContaining("não respondeu");
    }

    @Test
    void destinoRemotoSemChaveNaoSobe() {
        assertThatThrownBy(() -> new ClienteDoServicoDeAuditoria().trilhaRemota(RestClient.builder(),
                new ServicoDeAuditoriaPropriedades("http://localhost:1", "", Duration.ofMillis(500), Duration.ofSeconds(2))))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("chave");
    }

    private TrilhaDeAuditoria trilha(Duration timeoutLeitura) {
        String url = "http://localhost:" + servidor.getAddress().getPort();
        return new ClienteDoServicoDeAuditoria().trilhaRemota(RestClient.builder(),
                new ServicoDeAuditoriaPropriedades(url, "chave-de-teste", Duration.ofMillis(500), timeoutLeitura));
    }

    private void subir(Tratador tratador) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/", troca -> {
            try {
                tratador.tratar(troca);
            } finally {
                troca.close();
            }
        });
        servidor.start();
    }

    private static void responder(HttpExchange troca, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        troca.getResponseHeaders().add("Content-Type", "application/json");
        troca.sendResponseHeaders(status, bytes.length);
        troca.getResponseBody().write(bytes);
    }

    private static void dormir(Duration tempo) {
        try {
            Thread.sleep(tempo.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @FunctionalInterface
    interface Tratador {
        void tratar(HttpExchange troca) throws IOException;
    }
}
