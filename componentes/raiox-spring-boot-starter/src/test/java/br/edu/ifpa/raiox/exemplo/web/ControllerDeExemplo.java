package br.edu.ifpa.raiox.exemplo.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.edu.ifpa.raiox.exemplo.aplicacao.ServicoDeExemplo;

/** Controller de uma aplicacao ficticia, usado so nos testes do starter. */
@RestController
public class ControllerDeExemplo {

    private final ServicoDeExemplo servico;

    public ControllerDeExemplo(ServicoDeExemplo servico) {
        this.servico = servico;
    }

    @GetMapping("/api/saudacao")
    public String saudacao(@RequestParam String nome) {
        return servico.saudar(nome);
    }
}
