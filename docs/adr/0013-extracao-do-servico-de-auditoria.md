# ADR 0013 — Extração da auditoria como serviço, com banco e API próprios

- **Situação:** aceita (evolui a [ADR 0001](0001-monolito-modular.md): o monólito modular passa a ter um serviço satélite)
- **Data:** 2026-12-22
- **Autores:** Equipe 04: Hyago Rodrigues, João Pedro Oliveira, Luiz Flávio Pinto
- **Missão:** PF-1

## Contexto

O Projeto Final pede que o SaúdeCerta evolua para uma arquitetura baseada em serviços: dois processos, cada um com o seu banco, falando REST. A ADR 0001 preparou o terreno: os módulos só se conhecem pelo pacote `api` e o `ArquiteturaTest` proíbe ciclos. Restam quatro perguntas:

1. qual módulo extrair;
2. como os dois processos conversam;
3. o que acontece quando o serviço cai;
4. quanto isso custa.

Forças em jogo:

- **RNF02 e LGPD:** a trilha é prova. Quem administra o banco clínico não deveria conseguir apagá-la sem deixar rastro.
- **RNF07:** a agenda precisa estar disponível no horário da clínica. Uma falha em parte secundária não pode parar o atendimento.
- **RNF04:** novos módulos entram sem mexer no núcleo.

## Opções consideradas (qual módulo)

1. **Auditoria:** só recebe eventos (*fan-in*) e não chama ninguém. A leitura é rara (administração).
2. **Agenda:** domínio rico, mas o prontuário e o painel a consultam de forma síncrona em quase toda tela.
3. **Prontuário:** o dado mais sensível, mas depende da agenda (iniciar atendimento muda a consulta) e do cadastro.

## Decisão

**Extrair a auditoria** (`servico-auditoria/`, porta 8081, banco `auditoria`).

- A agenda (opção 2) colocaria uma chamada de rede em quase toda requisição do painel e do prontuário. Uma queda dela pararia a clínica. "Iniciar atendimento" (prontuário + agenda) viraria uma transação distribuída.
- O prontuário (opção 3) teria os mesmos problemas, além de dividir o dado clínico entre dois bancos.
- Com a auditoria e a entrega assíncrona ([ADR 0012](0012-auditoria-assincrona-caixa-de-saida.md)), o serviço sai do caminho crítico. A extração traz o ganho que justifica um serviço: **a trilha fica separada dos dados que ela audita**, em outro processo e outro banco, com credenciais próprias.

### Como os processos conversam

| Aspecto | Decisão | Alternativa descartada e motivo |
|---|---|---|
| Estilo | REST síncrono, **em lote**, chamado pelo despachante (fora da requisição do usuário) | Broker (RabbitMQ/Kafka): um único consumidor e cerca de 2 mil eventos por dia não pagam um contêiner a mais. A caixa de saída já faz o papel de *buffer*. |
| API | `POST /api/eventos` (202, `{aceitos, repetidos}`), `GET /api/registros?pacienteId=`, `GET /api/registros/integridade`; Swagger em `:8081/swagger-ui.html` | — |
| Contrato | JSON documentado no [README do serviço](../../servico-auditoria/README.md). **Sem biblioteca compartilhada de DTOs:** cada lado tem o seu (`RegistroDaTrilha` no monólito, `EventoRecebido` no serviço) e ignora campos que não conhece (leitor tolerante). | Jar de contrato compartilhado: acopla as versões dos dois processos, e atualizar um obriga a reimplantar o outro. |
| Evolução do contrato | Campo novo é opcional e não quebra ninguém. Mudança incompatível exige `/api/v2` em paralelo. | — |
| Data | ISO-8601 em texto, fixado no próprio tipo (`@JsonFormat`), para não depender da configuração do Jackson | Achado em teste: fora do Spring, o Jackson padrão serializava a data como *array*. |
| Autenticação serviço-a-serviço | Segredo compartilhado no cabeçalho `X-Api-Key`, comparado em tempo constante; usuários finais nunca chegam ao serviço | mTLS ou OAuth2 *client credentials*: mais fortes, mas exigem infraestrutura de certificados ou um servidor de autorização. Revisar se houver mais de um cliente ou se o serviço sair da rede interna. |
| Integridade | Hash encadeado SHA-256 por registro (retoma a ADR-002 da E2) e `GET /api/registros/integridade` aponta o primeiro registro adulterado | Só restringir `UPDATE`/`DELETE` no banco: não detecta quem tem acesso de DBA. |
| Banco | Próprio: H2 em memória para desenvolvimento, PostgreSQL `banco-auditoria` no `docker-compose.yml`. Nenhum outro processo o acessa. | Mesmo banco com outro *schema*: não isola credenciais nem a disponibilidade. |

### O que acontece quando o serviço está fora do ar

| Operação | Política | Medido (2 processos reais) |
|---|---|---|
| **Gravar evento** (toda operação auditada) | Caixa de saída e **nova tentativa** com espera exponencial (2 s → 5 min), **sem desistir**; o lote para na primeira falha para não insistir | 20 de 20 leituras de prontuário responderam **200** com o serviço derrubado; 22 eventos ficaram pendentes e foram entregues cerca de 1 s depois da volta; corrente de hashes íntegra |
| **Consultar a trilha** (administração) | **Timeout** curto (500 ms para conectar, 2 s para ler) e **falha rápida**: 503 com Problem Details, e a tela explica que os eventos estão guardados | `GET /api/auditoria` respondeu **503 em 60 ms** |
| Modo síncrono (opcional) | Falha rápida na própria operação | **Login respondeu 503 em 0,2 s**: a clínica para. Por isso não é o padrão. |

*Circuit breaker* não foi adotado: para a escrita, a espera exponencial da caixa de saída já impede martelar um serviço caído. A leitura é rara e tem timeout curto. Revisar se a leitura da trilha entrar em telas de uso frequente.

### Injeção de dependências: a troca sem tocar em quem usa

```
saudecerta.auditoria.destino = local  → TrilhaLocal   (tabela no monólito; padrão, usado nos testes)
                             = remoto → TrilhaRemota  (cliente HTTP, montado em ClienteDoServicoDeAuditoria)
saudecerta.auditoria.entrega = assincrona → AuditoriaAssincrona (padrão)
                             = sincrona   → AuditoriaSincrona
```

Os quatro módulos que auditam dependem só da interface `Auditoria`. O despachante e a consulta dependem só da porta `TrilhaDeAuditoria`. Uma regra nova do `ArquiteturaTest` garante que só o módulo de auditoria usa cliente HTTP (`quem_audita_nao_sabe_onde_a_trilha_mora`).

## Custo e benefício

| | Manter a auditoria no monólito | **Extrair a auditoria** | Extrair a agenda |
|---|---|---|---|
| Benefício principal | Simplicidade | Trilha isolada dos dados auditados; implantação e retenção independentes; base para outros consumidores | Escalar a agenda separadamente |
| Custo de implementar | Zero | Médio: novo projeto, cliente HTTP, chave, caixa de saída (0012) | Alto: painel e prontuário passam a depender de rede; transação distribuída |
| Custo de operar | 1 processo, 1 banco | **2 processos, 2 bancos**, chave para gerenciar, um segundo serviço para monitorar | O mesmo, com mais tráfego |
| Latência por operação | 4,6 ms (síncrona local) | 2,8 ms (assíncrona) | +1 chamada de rede por tela |
| Falha do serviço | — | Clínica segue; trilha atrasa | Clínica para |
| Risco | DBA do monólito altera a trilha sem rastro | Defasagem da trilha; chave vazada permite gravar eventos falsos (detectável, não impedível) | Falha em cascata |

## Consequências

- **Mais fácil:** reter, fazer backup e restringir o acesso à trilha de forma independente; ligar outros consumidores; trocar o banco da trilha.
- **Mais difícil:** subir o ambiente, agora com dois processos (o `docker-compose.yml` e o README explicam). A depuração atravessa a rede: o Raio-X mostra a faixa "Integração" no monólito e roda também dentro do serviço.
- **Limite conhecido:** o encadeamento de hashes exige um único escritor (`synchronized`). Com várias instâncias do serviço, a corrente teria de ser particionada.
- **Quando revisar:** um segundo cliente do serviço (chave → OAuth2), um segundo consumidor dos eventos (REST → broker), ou leitura frequente da trilha (*circuit breaker* e cache).

## Verificação

- `ServicoDeAuditoriaTest`: chave obrigatória, lote aceito, idempotência, validação, adulteração detectada.
- `EncadeamentoTest`: propriedades do hash encadeado.
- `TrilhaRemotaTest`: cliente HTTP contra um servidor HTTP real do JDK; chave enviada, 500 → indisponível, serviço lento → timeout em menos de 2 s, porta fechada → falha rápida.
- `AuditoriaAssincronaTest.ServicoForaDoAr`: a clínica atende, os eventos esperam e a trilha responde 503.
- Experimento manual com dois processos: [`docs/medicoes-raio-x.md`](../medicoes-raio-x.md), seção "Queda do serviço".
