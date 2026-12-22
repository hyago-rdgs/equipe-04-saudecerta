package br.edu.ifpa.servicoauditoria.seguranca;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Autenticacao servico-a-servico por SEGREDO COMPARTILHADO no cabecalho X-Api-Key.
 *
 * Os usuarios finais nunca falam com este servico: so o monolito, que ja autenticou
 * e autorizou o usuario (JWT + RBAC). Alternativas mais fortes (mTLS, token OAuth2
 * client-credentials) estao discutidas na ADR 0013 - para um unico cliente numa rede
 * interna, a chave e o melhor custo/beneficio.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ChaveDeAcessoFilter extends OncePerRequestFilter {

    public static final String CABECALHO = "X-Api-Key";

    private final byte[] chave;

    public ChaveDeAcessoFilter(@Value("${auditoria.chave}") String chave) {
        if (!StringUtils.hasText(chave)) {
            throw new IllegalStateException("Configure auditoria.chave: sem ela qualquer um gravaria na trilha.");
        }
        this.chave = chave.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // So a API de negocio exige chave; saude, documentacao e Raio-X ficam abertos na rede interna.
        String caminho = request.getRequestURI();
        return !caminho.startsWith("/api/") || caminho.startsWith("/api/raio-x");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String recebida = request.getHeader(CABECALHO);
        // Comparacao em tempo constante: nao vaza, pelo tempo de resposta, quantos caracteres acertou.
        if (recebida == null || !MessageDigest.isEqual(chave, recebida.getBytes(StandardCharsets.UTF_8))) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("{\"title\":\"Chave de acesso inválida\",\"status\":401,"
                    + "\"detail\":\"Informe a chave do serviço no cabeçalho " + CABECALHO + ".\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
