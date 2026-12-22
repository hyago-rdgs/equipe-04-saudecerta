package br.edu.ifpa.raiox;

import java.util.ArrayList;
import java.util.List;

import org.springframework.aop.Advisor;
import org.springframework.aop.aspectj.AspectJExpressionPointcutAdvisor;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Role;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

/**
 * Liga o Raio-X em qualquer aplicacao Spring Boot (servlet) que tenha o starter
 * no classpath e {@code raiox.ativo=true}. Nenhuma classe da aplicacao precisa
 * mudar: os componentes sao descobertos pelo pacote e interceptados por AOP.
 *
 * Cada bean e {@link ConditionalOnMissingBean}: a aplicacao pode substituir
 * qualquer peca (ex.: um armazem que grave em arquivo) declarando o seu proprio.
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "raiox", name = "ativo", havingValue = "true")
@EnableConfigurationProperties(RaioXPropriedades.class)
public class RaioXAutoConfiguration {

    private static final String REPOSITORIO_SPRING_DATA = "org.springframework.data.repository.Repository";

    @Bean
    @ConditionalOnMissingBean
    public RaioXArmazem raioXArmazem(RaioXPropriedades propriedades) {
        return new RaioXArmazem(propriedades.getLimite());
    }

    @Bean
    @ConditionalOnMissingBean
    public RaioXFilter raioXFilter(RaioXArmazem armazem, RaioXPropriedades propriedades) {
        return new RaioXFilter(armazem, propriedades.getPrefixo(), propriedades.getCaminho());
    }

    @Bean
    @ConditionalOnMissingBean
    public RaioXController raioXController(RaioXArmazem armazem) {
        return new RaioXController(armazem);
    }

    /**
     * O pointcut e montado a partir da configuracao (pacote-base e camadas). Por isso usamos um
     * Advisor programatico em vez de um @Aspect com expressao fixa no codigo.
     */
    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    @ConditionalOnMissingBean(name = "raioXAdvisor")
    public static Advisor raioXAdvisor(Environment ambiente) {
        RaioXPropriedades propriedades = Binder.get(ambiente)
                .bindOrCreate("raiox", RaioXPropriedades.class);
        String base = propriedades.getPacoteBase();
        if (!StringUtils.hasText(base)) {
            throw new IllegalStateException(
                    "Raio-X ativo sem raiox.pacote-base. Informe o pacote raiz da aplicacao, ex.: raiox.pacote-base=br.com.empresa.app");
        }
        AspectJExpressionPointcutAdvisor advisor = new AspectJExpressionPointcutAdvisor();
        advisor.setExpression(expressao(base, propriedades));
        advisor.setAdvice(new RaioXInterceptor(base, propriedades.getCamadas(), propriedades.getCamadaPadrao()));
        return advisor;
    }

    static String expressao(String base, RaioXPropriedades propriedades) {
        List<String> partes = new ArrayList<>();
        for (String segmento : propriedades.getCamadas().keySet()) {
            partes.add("within(" + base + ".." + segmento + "..*)");
        }
        if (ClassUtils.isPresent(REPOSITORIO_SPRING_DATA, RaioXAutoConfiguration.class.getClassLoader())) {
            partes.add("execution(* " + REPOSITORIO_SPRING_DATA + "+.*(..))");
        }
        return String.join(" || ", partes);
    }
}
