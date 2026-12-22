package br.edu.ifpa.servicoauditoria;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Servico de auditoria do SaudeCerta (PF-1).
 *
 * Responsabilidade unica: guardar a trilha "quem fez o que, quando" e responder
 * consultas sobre ela. Nao conhece pacientes, consultas nem usuarios do monolito:
 * so recebe identificadores e textos. Camadas: web -> aplicacao -> persistencia.
 */
@SpringBootApplication
public class ServicoDeAuditoriaApplication {

    public static void main(String[] args) {
        SpringApplication.run(ServicoDeAuditoriaApplication.class, args);
    }
}
