package br.edu.ifpa.servicoauditoria;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * O servico pela sua API, como o monolito o enxerga. Cada teste usa pacientes
 * proprios para nao depender da ordem de execucao.
 */
@SpringBootTest(properties = "auditoria.chave=chave-de-teste")
@AutoConfigureMockMvc
class ServicoDeAuditoriaTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate banco;

    @Test
    @DisplayName("sem a chave de acesso, nada entra nem sai da trilha")
    void exigeChave() throws Exception {
        mvc.perform(get("/api/registros")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/registros").header("X-Api-Key", "errada")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/eventos").contentType(MediaType.APPLICATION_JSON).content(lote(evento(UUID.randomUUID(), 100))))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("recebe um lote, guarda a hora da operacao e responde por paciente")
    void recebeEConsulta() throws Exception {
        mvc.perform(comChave(post("/api/eventos")).content(lote(evento(UUID.randomUUID(), 201), evento(UUID.randomUUID(), 202))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.aceitos").value(2))
                .andExpect(jsonPath("$.repetidos").value(0));

        mvc.perform(comChave(get("/api/registros")).param("pacienteId", "201"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Raio-X")) // o componente reutilizavel tambem roda aqui
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].acao").value("PRONTUARIO_LIDO"))
                .andExpect(jsonPath("$[0].quando").value("2026-12-01T10:00:00"))
                .andExpect(jsonPath("$[0].recebidoEm").exists())
                .andExpect(jsonPath("$[0].hash").isString());
    }

    @Test
    @DisplayName("reenvio do mesmo evento e aceito sem duplicar (entrega pelo menos uma vez)")
    void idempotente() throws Exception {
        String repetido = evento(UUID.randomUUID(), 301);
        mvc.perform(comChave(post("/api/eventos")).content(lote(repetido))).andExpect(jsonPath("$.aceitos").value(1));
        mvc.perform(comChave(post("/api/eventos")).content(lote(repetido, evento(UUID.randomUUID(), 301))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.aceitos").value(1))
                .andExpect(jsonPath("$.repetidos").value(1));

        mvc.perform(comChave(get("/api/registros")).param("pacienteId", "301"))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("lote invalido responde 400 com Problem Details")
    void validaOLote() throws Exception {
        mvc.perform(comChave(post("/api/eventos")).content("[]")).andExpect(status().isBadRequest());
        mvc.perform(comChave(post("/api/eventos")).content("[{\"eventoId\":\"x\",\"acao\":\"LOGIN\"}]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Requisição inválida"));
    }

    @Test
    @DirtiesContext
    @DisplayName("alterar um registro direto no banco quebra a corrente de hashes - e a verificacao aponta onde")
    void detectaAdulteracao() throws Exception {
        mvc.perform(comChave(post("/api/eventos"))
                .content(lote(evento(UUID.randomUUID(), 401), evento(UUID.randomUUID(), 402), evento(UUID.randomUUID(), 403))))
                .andExpect(status().isAccepted());
        mvc.perform(comChave(get("/api/registros/integridade")))
                .andExpect(jsonPath("$.integra").value(true));

        Long alvo = banco.queryForObject("select id from registro where paciente_id = 402", Long.class);
        banco.update("update registro set usuario = 'ninguem' where id = ?", alvo);

        mvc.perform(comChave(get("/api/registros/integridade")))
                .andExpect(jsonPath("$.integra").value(false))
                .andExpect(jsonPath("$.primeiroDivergente").value(alvo));
    }

    private static MockHttpServletRequestBuilder comChave(MockHttpServletRequestBuilder pedido) {
        return pedido.header("X-Api-Key", "chave-de-teste").contentType(MediaType.APPLICATION_JSON);
    }

    private static String evento(UUID id, long pacienteId) {
        return """
                {"eventoId":"%s","quando":"2026-12-01T10:00:00","usuario":"ana","perfil":"PROFISSIONAL",
                 "acao":"PRONTUARIO_LIDO","recurso":"Paciente","recursoId":%d,"pacienteId":%d}"""
                .formatted(id, pacienteId, pacienteId);
    }

    private static String lote(String... eventos) {
        return "[" + String.join(",", eventos) + "]";
    }
}
