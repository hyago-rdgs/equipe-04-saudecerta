# Serviço de Auditoria do SaúdeCerta

**Versão 1.0.0** · porta **8081** · banco próprio · [ADR 0013](../docs/adr/0013-extracao-do-servico-de-auditoria.md)

Guarda a trilha "quem fez o quê, em qual paciente, e quando" do SaúdeCerta. Foi extraído do monólito no Projeto Final (PF-1). Os usuários nunca falam com ele: só o monólito, que entrega os eventos em lote a partir da sua caixa de saída ([ADR 0012](../docs/adr/0012-auditoria-assincrona-caixa-de-saida.md)) e consulta a trilha para a tela de auditoria.

## Rodar

```sh
# na raiz do repositório
mvn install                                                    # compila e testa tudo
java -jar servico-auditoria/target/servico-auditoria-1.0.0.jar # ou: mvn -pl servico-auditoria spring-boot:run
```

- Saúde: <http://localhost:8081/actuator/health>
- Documentação da API: <http://localhost:8081/swagger-ui.html>
- Raio-X (o mesmo componente do monólito): `GET http://localhost:8081/api/raio-x`

Para o monólito usar este serviço: `--saudecerta.auditoria.destino=remoto`. Veja o [README da raiz](../README.md).

## API (o contrato com o monólito)

Toda chamada a `/api/**`, exceto `/api/raio-x`, exige o cabeçalho `X-Api-Key` com o valor de `auditoria.chave`. Sem ele, a resposta é `401` com Problem Details.

### `POST /api/eventos`

Recebe um lote de 1 a 500 eventos. **Idempotente pelo `eventoId`**: um evento repetido é ignorado sem erro, porque o monólito entrega "pelo menos uma vez".

```json
[
  { "eventoId": "8c1e...-36-caracteres", "quando": "2026-12-22T18:42:33.223",
    "usuario": "ana", "perfil": "PROFISSIONAL", "acao": "PRONTUARIO_LIDO",
    "recurso": "Paciente", "recursoId": 2, "pacienteId": 2, "detalhe": null }
]
```

| Campo | Obrigatório | Limite |
|---|---|---|
| `eventoId` | sim | 36 |
| `quando` (hora da operação no monólito, ISO-8601) | sim | — |
| `acao` | sim | 40 |
| `usuario`, `perfil`, `recurso`, `detalhe` | não | 60, 20, 40, 300 |
| `recursoId`, `pacienteId` | não | — |

Resposta `202 Accepted`: `{ "aceitos": 1, "repetidos": 0 }`. Lote inválido: `400`.

### `GET /api/registros?pacienteId={id}`

Os 200 registros mais recentes, opcionalmente só os de um paciente. Cada item traz os campos acima e mais:

- `recebidoEm`: hora em que chegou aqui. A diferença para `quando` é a defasagem da entrega assíncrona.
- `hash`: elo do registro na corrente.

### `GET /api/registros/integridade`

Recalcula a corrente de hashes desde o primeiro registro: `{ "integra": true, "registrosConferidos": 23, "primeiroDivergente": null }`. Se alguém alterar ou apagar um registro direto no banco, `integra` vira `false` e `primeiroDivergente` aponta o registro.

### Evolução do contrato

- Campos novos são **opcionais**. Os dois lados ignoram o que não conhecem (leitor tolerante).
- Renomear ou remover campo ou caminho exige `/api/v2` em paralelo, até o monólito migrar.
- Não existe biblioteca compartilhada de DTOs, de propósito: cada processo é implantado no seu ritmo.

## Configuração

| Propriedade | Padrão | Observação |
|---|---|---|
| `server.port` | `8081` | |
| `auditoria.chave` | `troque-esta-chave-em-producao` | **Troque.** Deve ser igual a `saudecerta.auditoria.servico.chave` no monólito. Variável de ambiente: `AUDITORIA_CHAVE`. |
| `spring.datasource.*` | H2 em memória | Perfil `postgres`: `AUDITORIA_DB_URL`, `AUDITORIA_DB_USUARIO`, `AUDITORIA_DB_SENHA` (padrão `localhost:5433/auditoria`) |
| `raiox.ativo` | `true` | Componente reutilizável Raio-X |

## Estrutura

```
br.edu.ifpa.servicoauditoria
├── seguranca/   ChaveDeAcessoFilter          (X-Api-Key, comparação em tempo constante)
├── web/         RegistroController, TratadorDeErros
├── aplicacao/   TrilhaService                (receber idempotente, consultar, verificar integridade)
├── modelo/      Registro, Encadeamento       (SHA-256 encadeado)
├── persistencia/RegistroRepository
└── config/      RelogioConfig
```

## Limites conhecidos

- O encadeamento exige **um escritor por vez** (`synchronized`). Com várias instâncias, a corrente teria de ser particionada.
- A chave compartilhada autentica o cliente, mas não impede quem a tenha de gravar eventos falsos. Esses eventos ficam registrados e encadeados. Alternativas mais fortes estão na ADR 0013.
- Com H2 em memória, a trilha some ao reiniciar o serviço. Use o perfil `postgres` (`docker compose up -d banco-auditoria`).

## Testes

`ServicoDeAuditoriaTest` (chave, recebimento, idempotência, validação, adulteração) e `EncadeamentoTest`.
