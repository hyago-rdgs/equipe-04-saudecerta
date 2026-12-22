package br.edu.ifpa.raiox;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuracao do Raio-X (prefixo {@code raiox}). E a interface publica do
 * componente junto com o endpoint e o cabecalho X-Raio-X: mudar o nome ou o
 * significado de uma destas propriedades e uma mudanca MAJOR (ver README).
 */
@ConfigurationProperties(prefix = "raiox")
public class RaioXPropriedades {

    /** Liga o Raio-X. Desligado, nenhum bean do componente e criado. */
    private boolean ativo = false;

    /** Pacote raiz da aplicacao observada (obrigatorio quando ativo). Ex.: br.edu.ifpa.saudecerta */
    private String pacoteBase;

    /** Apenas requisicoes cujo caminho comeca com este prefixo sao rastreadas. */
    private String prefixo = "/api/";

    /** Onde o endpoint de consulta dos rastros fica exposto. */
    private String caminho = "/api/raio-x";

    /** Quantos rastros ficam em memoria. */
    private int limite = 60;

    /**
     * Segmento de pacote -> nome da camada exibido no rastro. A ordem importa: vence o primeiro
     * segmento encontrado. Entradas configuradas pela aplicacao se somam a estas.
     */
    private Map<String, String> camadas = new LinkedHashMap<>(Map.of());

    /** Nome usado quando o pacote nao casa com nenhum segmento de {@link #camadas}. */
    private String camadaPadrao = "Infraestrutura";

    public RaioXPropriedades() {
        camadas.put("web", "Apresentação");
        camadas.put("aplicacao", "Aplicação");
        camadas.put("persistencia", "Persistência");
        camadas.put("remoto", "Integração");
    }

    public boolean isAtivo() { return ativo; }
    public void setAtivo(boolean ativo) { this.ativo = ativo; }
    public String getPacoteBase() { return pacoteBase; }
    public void setPacoteBase(String pacoteBase) { this.pacoteBase = pacoteBase; }
    public String getPrefixo() { return prefixo; }
    public void setPrefixo(String prefixo) { this.prefixo = prefixo; }
    public String getCaminho() { return caminho; }
    public void setCaminho(String caminho) { this.caminho = caminho; }
    public int getLimite() { return limite; }
    public void setLimite(int limite) { this.limite = limite; }
    public Map<String, String> getCamadas() { return camadas; }
    public void setCamadas(Map<String, String> camadas) { this.camadas = camadas; }
    public String getCamadaPadrao() { return camadaPadrao; }
    public void setCamadaPadrao(String camadaPadrao) { this.camadaPadrao = camadaPadrao; }
}
