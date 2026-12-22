package br.edu.ifpa.raiox;

import java.io.IOException;
import java.util.UUID;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Abre um rastro para cada chamada cujo caminho comeca com {@code raiox.prefixo}
 * e devolve o identificador no cabecalho X-Raio-X. A interface usa esse
 * identificador para buscar o rastro em {@code raiox.caminho}/{id}.
 */
public class RaioXFilter extends OncePerRequestFilter {

    public static final String CABECALHO = "X-Raio-X";

    private final RaioXArmazem armazem;
    private final String prefixo;
    private final String caminhoDoProprioRaioX;

    public RaioXFilter(RaioXArmazem armazem, String prefixo, String caminhoDoProprioRaioX) {
        this.armazem = armazem;
        this.prefixo = prefixo;
        this.caminhoDoProprioRaioX = caminhoDoProprioRaioX;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String caminho = request.getRequestURI();
        return !caminho.startsWith(prefixo) || caminho.startsWith(caminhoDoProprioRaioX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String id = UUID.randomUUID().toString().substring(0, 8);
        Rastro rastro = new Rastro(id, request.getMethod(), request.getRequestURI());
        response.setHeader(CABECALHO, id);
        RaioXContexto.iniciar(rastro);
        long inicio = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            rastro.concluir(response.getStatus(), System.nanoTime() - inicio);
            armazem.guardar(rastro);
            RaioXContexto.limpar();
        }
    }
}
