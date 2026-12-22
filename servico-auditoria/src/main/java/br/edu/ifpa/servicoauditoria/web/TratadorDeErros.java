package br.edu.ifpa.servicoauditoria.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

/** Erros no mesmo formato do monolito (RFC 9457 - Problem Details). */
@RestControllerAdvice
public class TratadorDeErros {

    @ExceptionHandler({MethodArgumentNotValidException.class, HandlerMethodValidationException.class,
            HttpMessageNotReadableException.class})
    public ProblemDetail invalido(Exception e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Lote inválido: confira eventoId, quando e acao de cada evento (lote de 1 a 500 eventos).");
        p.setTitle("Requisição inválida");
        return p;
    }
}
