package br.edu.ifpa.raiox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import br.edu.ifpa.raiox.exemplo.aplicacao.ServicoDeExemplo;
import br.edu.ifpa.raiox.exemplo.web.ControllerDeExemplo;

/**
 * Testa o componente como um consumidor o usaria: uma aplicacao web qualquer,
 * com o starter no classpath, ligado ou nao por propriedade.
 */
class RaioXAutoConfigurationTest {

    private final WebApplicationContextRunner aplicacao = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RaioXAutoConfiguration.class, AopAutoConfiguration.class,
                    WebMvcAutoConfiguration.class, DispatcherServletAutoConfiguration.class,
                    HttpMessageConvertersAutoConfiguration.class, JacksonAutoConfiguration.class))
            .withBean(ServicoDeExemplo.class)
            .withBean(ControllerDeExemplo.class);

    @Test
    void desligadoPorPadraoNaoCriaNenhumBean() {
        aplicacao.run(contexto -> {
            assertThat(contexto).doesNotHaveBean(RaioXFilter.class);
            assertThat(contexto).doesNotHaveBean(RaioXArmazem.class);
            assertThat(contexto).doesNotHaveBean(RaioXController.class);
        });
    }

    @Test
    void ativoSemPacoteBaseFalhaComMensagemClara() {
        aplicacao.withPropertyValues("raiox.ativo=true").run(contexto -> {
            assertThat(contexto).hasFailed();
            assertThat(contexto.getStartupFailure()).rootCause().hasMessageContaining("raiox.pacote-base");
        });
    }

    @Test
    void rastreiaAsCamadasDeUmaRequisicao() {
        aplicacao.withPropertyValues("raiox.ativo=true", "raiox.pacote-base=br.edu.ifpa.raiox.exemplo")
                .run(contexto -> {
                    MockMvc mvc = MockMvcBuilders.webAppContextSetup(contexto)
                            .addFilters(contexto.getBean(RaioXFilter.class)).build();

                    String id = mvc.perform(get("/api/saudacao").param("nome", "Ana"))
                            .andExpect(status().isOk())
                            .andExpect(header().exists(RaioXFilter.CABECALHO))
                            .andReturn().getResponse().getHeader(RaioXFilter.CABECALHO);

                    mvc.perform(get("/api/raio-x/" + id))
                            .andExpect(status().isOk())
                            .andExpect(jsonPath("$.passos[0].camada").value("Apresentação"))
                            .andExpect(jsonPath("$.passos[0].componente").value("ControllerDeExemplo"))
                            .andExpect(jsonPath("$.passos[1].camada").value("Aplicação"))
                            .andExpect(jsonPath("$.passos[1].profundidade").value(1));

                    mvc.perform(get("/api/raio-x/naoexiste")).andExpect(status().isNotFound());
                });
    }

    @Test
    void camadasConfiguradasSeSomamAsPadrao() {
        aplicacao.withPropertyValues("raiox.ativo=true", "raiox.pacote-base=br.edu.ifpa.raiox.exemplo",
                "raiox.camadas.mensageria=Mensageria").run(contexto -> {
                    RaioXPropriedades propriedades = contexto.getBean(RaioXPropriedades.class);
                    assertThat(propriedades.getCamadas()).containsAllEntriesOf(
                            Map.of("web", "Apresentação", "mensageria", "Mensageria"));
                });
    }

    @Test
    void classificaPeloSegmentoDoPacote() {
        RaioXInterceptor interceptor = new RaioXInterceptor("br.edu.ifpa.raiox.exemplo",
                new RaioXPropriedades().getCamadas(), "Infraestrutura");
        assertThat(interceptor.camadaDe(ControllerDeExemplo.class)).isEqualTo("Apresentação");
        assertThat(interceptor.camadaDe(ServicoDeExemplo.class)).isEqualTo("Aplicação");
        assertThat(interceptor.camadaDe(String.class)).isEqualTo("Infraestrutura");
    }
}
