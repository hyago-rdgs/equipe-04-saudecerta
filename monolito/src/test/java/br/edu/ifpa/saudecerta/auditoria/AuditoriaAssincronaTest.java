package br.edu.ifpa.saudecerta.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * PF-2 de ponta a ponta, com a aplicacao inteira no ar e o despacho AUTOMATICO ligado.
 */
class AuditoriaAssincronaTest {

    static String entrar(MockMvc mvc, ObjectMapper json, String login) throws Exception {
        String corpo = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("login", login, "senha", "saude123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(corpo).get("token").asText();
    }

    @Nested
    @SpringBootTest(properties = "saudecerta.auditoria.despacho.varredura-ms=200")
    @AutoConfigureMockMvc
    @DisplayName("destino local, despacho automatico")
    class DestinoLocal {

        @Autowired
        MockMvc mvc;

        @Autowired
        ObjectMapper json;

        @Test
        @DisplayName("a leitura do prontuario chega a trilha sozinha, fora da requisicao")
        void leituraChegaATrilhaForaDaRequisicao() throws Exception {
            mvc.perform(get("/api/pacientes/3/prontuario").header("Authorization", entrar(mvc, json, "ana")))
                    .andExpect(status().isOk());
            String admin = entrar(mvc, json, "admin");

            String trilha = "";
            for (int tentativa = 0; tentativa < 50 && !trilha.contains("PRONTUARIO_LIDO"); tentativa++) {
                Thread.sleep(100);
                trilha = mvc.perform(get("/api/auditoria").param("pacienteId", "3").header("Authorization", admin))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            }

            assertThat(trilha).as("registro entregue em ate 5 s").contains("PRONTUARIO_LIDO", "\"usuario\":\"ana\"");
            mvc.perform(get("/api/auditoria/situacao").header("Authorization", admin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.entrega").value("assincrona"))
                    .andExpect(jsonPath("$.destino").value(org.hamcrest.Matchers.startsWith("local")));
        }
    }

    @Nested
    @SpringBootTest(properties = {
            "saudecerta.auditoria.destino=remoto",
            // Porta 9 (discard): nada escuta nela - o servico de auditoria esta "fora do ar".
            "saudecerta.auditoria.servico.url=http://localhost:9",
            "saudecerta.auditoria.servico.timeout-conexao=300ms",
            "saudecerta.auditoria.despacho.automatico=false" })
    @AutoConfigureMockMvc
    @DisplayName("destino remoto, servico de auditoria fora do ar")
    class ServicoForaDoAr {

        @Autowired
        MockMvc mvc;

        @Autowired
        ObjectMapper json;

        @Test
        @DisplayName("a clinica continua atendendo; os eventos esperam na caixa de saida; a consulta da trilha falha rapido")
        void clinicaContinuaAtendendo() throws Exception {
            String admin = entrar(mvc, json, "admin");
            long antes = pendentes(admin);

            // Operacao clinica auditada: responde normalmente mesmo sem o servico.
            mvc.perform(get("/api/pacientes/1/prontuario").header("Authorization", entrar(mvc, json, "rafael")))
                    .andExpect(status().isOk());

            // A tentativa de entrega falha, mas nada se perde.
            mvc.perform(post("/api/auditoria/despacho").header("Authorization", admin))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ultimaFalha").value(org.hamcrest.Matchers.containsString("não respondeu")));
            assertThat(pendentes(admin)).isGreaterThanOrEqualTo(antes + 2); // login do rafael + leitura

            // Ler a trilha depende do servico: 503 com Problem Details, sem esperar indefinidamente.
            mvc.perform(get("/api/auditoria").header("Authorization", admin))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.title").value("Serviço indisponível"));
        }

        private long pendentes(String admin) throws Exception {
            String corpo = mvc.perform(get("/api/auditoria/situacao").header("Authorization", admin))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            return json.readTree(corpo).get("pendentes").asLong();
        }
    }
}
