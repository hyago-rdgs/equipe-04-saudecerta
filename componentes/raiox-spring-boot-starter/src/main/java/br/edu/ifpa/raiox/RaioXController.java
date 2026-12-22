package br.edu.ifpa.raiox;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Expoe os rastros guardados. Nao e anotado com @Component: quem o registra e a
 * {@link RaioXAutoConfiguration}, apenas quando {@code raiox.ativo=true}.
 * A aplicacao que usa o starter decide quem pode chamar este endpoint (ex.: Spring Security).
 */
@RestController
@RequestMapping("${raiox.caminho:/api/raio-x}")
public class RaioXController {

    private final RaioXArmazem armazem;

    public RaioXController(RaioXArmazem armazem) {
        this.armazem = armazem;
    }

    @GetMapping
    public List<Rastro> recentes() {
        return armazem.recentes();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Rastro> buscar(@PathVariable String id) {
        return ResponseEntity.of(armazem.buscar(id));
    }
}
