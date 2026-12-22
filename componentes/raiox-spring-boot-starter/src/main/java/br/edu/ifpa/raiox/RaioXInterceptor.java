package br.edu.ifpa.raiox;

import java.util.Map;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.ProxyMethodInvocation;
import org.springframework.util.ClassUtils;

/**
 * Observa as chamadas entre camadas usando AOP, sem tocar no codigo de negocio.
 *
 * A camada de cada componente e deduzida do NOME DO PACOTE, segundo o mapa
 * {@code raiox.camadas} (por padrao: web, aplicacao, persistencia, remoto).
 * Objetos que o Spring nao gerencia (ex.: o dominio) nao sao interceptados e,
 * portanto, nao aparecem no rastro.
 */
public class RaioXInterceptor implements MethodInterceptor {

    private final String pacoteBase;
    private final Map<String, String> camadas;
    private final String camadaPadrao;

    public RaioXInterceptor(String pacoteBase, Map<String, String> camadas, String camadaPadrao) {
        this.pacoteBase = pacoteBase;
        this.camadas = camadas;
        this.camadaPadrao = camadaPadrao;
    }

    @Override
    public Object invoke(MethodInvocation chamada) throws Throwable {
        Rastro rastro = RaioXContexto.atual();
        if (rastro == null) {
            // Fora de uma requisicao HTTP (ex.: tarefa agendada): nada a registrar.
            return chamada.proceed();
        }
        Class<?> tipo = tipoDoComponente(chamada);
        Passo passo = rastro.entrar(camadaDe(tipo), tipo.getSimpleName(), chamada.getMethod().getName());
        long inicio = System.nanoTime();
        try {
            return chamada.proceed();
        } finally {
            rastro.sair(passo, System.nanoTime() - inicio);
        }
    }

    /** Repositorios Spring Data sao proxies: procuramos a interface declarada no projeto. */
    private Class<?> tipoDoComponente(MethodInvocation chamada) {
        Class<?> tipo = ClassUtils.getUserClass(chamada.getThis().getClass());
        if (tipo.getName().startsWith(pacoteBase)) {
            return tipo;
        }
        if (chamada instanceof ProxyMethodInvocation proxy) {
            for (Class<?> contrato : ClassUtils.getAllInterfaces(proxy.getProxy())) {
                if (contrato.getName().startsWith(pacoteBase)) {
                    return contrato;
                }
            }
        }
        return tipo;
    }

    String camadaDe(Class<?> tipo) {
        String pacote = tipo.getPackageName() + ".";
        for (Map.Entry<String, String> camada : camadas.entrySet()) {
            if (pacote.contains("." + camada.getKey() + ".")) {
                return camada.getValue();
            }
        }
        return camadaPadrao;
    }
}
