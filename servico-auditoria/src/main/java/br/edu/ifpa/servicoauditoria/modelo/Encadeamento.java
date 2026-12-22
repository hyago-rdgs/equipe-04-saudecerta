package br.edu.ifpa.servicoauditoria.modelo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Hash encadeado da trilha: hash(n) = SHA-256(hash(n-1) | conteudo(n)).
 *
 * Alterar ou apagar um registro no banco quebra a corrente a partir dele, e a
 * verificacao (GET /api/registros/integridade) aponta onde. Nao impede a
 * adulteracao - torna-a DETECTAVEL, que e o que uma trilha de auditoria precisa.
 */
public final class Encadeamento {

    /** Valor "anterior" do primeiro registro da trilha. */
    public static final String ORIGEM = "0".repeat(64);

    private Encadeamento() {
    }

    public static String hash(String hashAnterior, Object... conteudo) {
        String canonico = Stream.of(conteudo).map(c -> Objects.toString(c, "")).collect(Collectors.joining("|"));
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(hashAnterior.getBytes(StandardCharsets.UTF_8));
            sha.update((byte) '|');
            return HexFormat.of().formatHex(sha.digest(canonico.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 é obrigatório em toda JVM", e);
        }
    }
}
