# Defesa do Projeto Final — decisões, tradeoffs e custo/benefício

> IFPA · TADS · Desenvolvimento de Aplicações Multicamadas · 2026.2 · Prof. Márcio Goes
> Equipe 04: Hyago Fernando F. Rodrigues · João Pedro Oliveira · Luiz Flávio de Oliveira Pinto

Este documento é o roteiro da apresentação. Cada seção corresponde a um bloco da fala; os números vêm de [`medicoes-raio-x.md`](medicoes-raio-x.md), e o detalhe de cada decisão está na ADR citada.

---

## 1. O que entregamos (1 min)

| Pedido | Entrega | Onde |
|---|---|---|
| Extração de um serviço com API própria | **Serviço de Auditoria**: processo próprio (8081), banco próprio, REST + Swagger, hash encadeado | `servico-auditoria/`, ADR 0013 |
| Componentes reutilizáveis e injeção de dependências | **Starter Raio-X 1.0.0**, usado pelo monólito e pelo serviço; portas e adaptadores escolhidos por configuração | `componentes/`, ADR 0014, `arquitetura.md` §5 |
| Recurso arquitetural em funcionamento | **Auditoria assíncrona** de acesso ao prontuário, com caixa de saída transacional e nova tentativa | `monolito/.../auditoria`, ADR 0012 |
| Documentação consolidada e coerente com o código | C4 final, 3 ADRs novas, rastreabilidade com 5 requisitos novos, mapa de coerência E2 × código | `docs/README.md`, `docs/arquitetura.md` |
| Defesa | Este documento + demonstração ao vivo | — |

**Testes:** `mvn install` na raiz roda **96 testes verdes**: 5 do starter, 8 do serviço e 83 do monólito, incluindo os 66 que já existiam e as 12 regras do `ArquiteturaTest`.

---

## 2. A decisão central: por que a auditoria? (2 min)

O critério foi **extrair o que sai do caminho crítico e ganha algo com o isolamento.**

- A **auditoria** só recebe (*fan-in*) e não chama ninguém. Isolada, a trilha fica num banco que o DBA clínico não administra, uma exigência de prova (LGPD, RNF02). A integridade ficou verificável pelo hash encadeado.
- A **agenda** seria a escolha "mais rica", mas o painel e o prontuário a consultam em quase toda tela. Extraí-la colocaria a rede no caminho de tudo e faria uma queda dela parar a clínica. "Iniciar atendimento" viraria uma transação distribuída.

> **Tradeoff assumido:** extraímos o módulo com *menos* acoplamento, não o mais "vistoso". O ganho é segregação e disponibilidade, não escala.

---

## 3. O problema que a extração criou e como resolvemos (3 min)

Ao extrair, o caminho ingênuo é trocar a chamada local por HTTP. **Medimos** esse caminho (modo B) e ele piora tudo:

| | Antes (síncrona, local) | Extração ingênua (síncrona, HTTP) | **Nossa solução (assíncrona, HTTP)** |
|---|---:|---:|---:|
| Custo da auditoria na leitura do prontuário (mediana) | 4,6 ms | 25,8 ms | **2,8 ms** |
| Leitura do prontuário, p95 | 27,4 ms | 55,0 ms | **27,9 ms** |
| Serviço de auditoria fora do ar | — | **Login 503: a clínica para** | **Clínica segue; 0 eventos perdidos** |

A solução é a **caixa de saída transacional** (ADR 0012). O evento é gravado no banco do monólito, na mesma transação da operação. Um despachante em segundo plano o entrega ao serviço, com nova tentativa e espera exponencial.

**A pergunta da missão: e se o processo cair entre a operação e a gravação do evento?** O evento já está na tabela, no mesmo commit da operação. Quando o processo volta, a varredura o entrega. Se cair *durante* a entrega, ele é reenviado e o serviço descarta o repetido pelo `eventoId`.

### O que perdemos (e dizemos com clareza)

| Perda | Tamanho medido | Por que aceitamos |
|---|---|---|
| Trilha eventual | Defasagem de 28 ms na mediana; 18,8 s durante uma queda de cerca de 19 s | O RNF02 tolera 1 min |
| Duplicatas possíveis ("pelo menos uma vez") | — | Destino idempotente pelo `eventoId`, com teste |
| Consulta da trilha depende do serviço | 503 em 60 ms quando ele cai | A leitura é rara (administração); os eventos novos não se perdem |
| Mais coisas para operar | +1 processo, +1 banco, +1 tabela, +1 chave | É o preço de isolar a prova |
| Perda do banco do monólito leva os eventos não entregues | — | Mesma sorte das operações; backup + monitoramento de `pendentes` |

---

## 4. Decisões de comunicação e falha (2 min)

| Decisão | Escolha | Por que não a alternativa |
|---|---|---|
| Transporte | REST em lote, chamado pelo despachante | **Broker:** 1 consumidor e cerca de 2 mil eventos por dia não pagam um contêiner; a caixa de saída já é o *buffer* |
| Contrato | JSON documentado, leitor tolerante, `/v2` para mudanças incompatíveis | **Jar de DTOs compartilhado:** acopla a implantação dos dois processos |
| Escrita com o serviço fora | Nova tentativa, espera exponencial 2 s → 5 min, sem desistir | **Desistir após N tentativas:** seria um acesso sem registro |
| Leitura com o serviço fora | Timeout curto (0,5 s / 2 s) + falha rápida 503 | **Esperar:** prende threads; *circuit breaker*: complexidade sem uso frequente que a justifique |
| Autenticação entre serviços | `X-Api-Key`, comparada em tempo constante | **mTLS / OAuth2:** exigem certificados ou um servidor de autorização para um único cliente |
| Integridade | Hash encadeado + endpoint de verificação | **Só permissão no banco:** não detecta o DBA |

---

## 5. Componente reutilizável e injeção de dependências (2 min)

**Raio-X → `raiox-spring-boot-starter` 1.0.0** (ADR 0014):

- autoconfiguração ligada por propriedade, com pacote-base e camadas configuráveis e beans substituíveis (`@ConditionalOnMissingBean`);
- **segundo consumidor real**: o próprio serviço de auditoria, não um projeto de brinquedo;
- SemVer documentado, com o que é interface pública e o que muda MAJOR, MINOR ou PATCH.

Por que não o CPF ou o tratamento de erros? O tratamento de erros está acoplado às exceções do SaúdeCerta. O CPF é um objeto de valor sem Spring, que não exercita injeção de dependências.

**Injeção de dependências como mecanismo de arquitetura** (não só "usar `@Autowired`"):

```
Auditoria          ← AuditoriaAssincrona | AuditoriaSincrona      (saudecerta.auditoria.entrega)
TrilhaDeAuditoria  ← TrilhaLocal | TrilhaRemota                    (saudecerta.auditoria.destino)
CaixaDeSaida       ← CaixaDeSaidaJpa | CaixaDeSaidaEmMemoria (teste)
Clock              ← sistema | fixo/ajustável (teste)
```

**Prova:** nenhum dos 4 módulos que auditam mudou uma linha para a auditoria virar outro processo. O `DespachanteDaAuditoriaTest` testa queda, espera exponencial e reentrega **sem Spring, sem banco e sem rede**.

---

## 6. Custo/benefício consolidado (1 min)

| | Custo | Benefício |
|---|---|---|
| Serviço extraído | +1 processo, +1 banco, contrato a manter, chave a gerenciar | Trilha isolada e verificável; implantação e retenção independentes; base para outros consumidores |
| Caixa de saída | 1 tabela, 1 despachante, trilha eventual | Nenhum evento perdido; a queda do serviço não para a clínica; −1,7 ms por leitura |
| Starter | Build multimódulo (`mvn install` na raiz), versionamento | Uma correção vale para os dois processos; observação idêntica nos dois lados |
| Hash encadeado | Um escritor por vez no serviço | Adulteração detectável |

**O que faríamos diferente com mais tempo:** Flyway e versionamento de esquema (ADR-006 da E2, ainda lacuna); monitoramento da idade do pendente mais antigo com alerta; Testcontainers com PostgreSQL nos testes de integração; `docker compose` executado no CI.

---

## 7. Roteiro de demonstração ao vivo (6 a 8 min)

**Preparação** (antes da aula), na raiz do repositório:

```sh
mvn install                                                    # 96 testes verdes
java -jar servico-auditoria/target/servico-auditoria-1.0.0.jar # terminal 1
java -jar monolito/target/saudecerta-1.0.0.jar --saudecerta.auditoria.destino=remoto   # terminal 2
```

| # | Faça | Mostre / diga |
|---|---|---|
| 1 | <http://localhost:8081/swagger-ui.html> e <http://localhost:8081/actuator/health> | Dois processos, duas portas, o banco do serviço no `health` |
| 2 | Interface em <http://localhost:8080>, entre como `ana`, abra o Raio-X e abra o prontuário de um paciente | No rastro, só `AuditoriaAssincrona.registrar → CaixaDeSaidaJpa.guardar` (cerca de 2 ms). A entrega não aparece: é outra thread |
| 3 | Entre como `admin` → **Auditoria** | O registro `Leu prontuário` já está lá; o painel mostra "Assíncrona", "0 aguardando entrega" e o destino `serviço de auditoria em http://localhost:8081` |
| 4 | **Derrube o terminal 1** (Ctrl+C). Entre como `ana` e abra 3 prontuários | Tudo responde normalmente: **a clínica não depende do serviço** |
| 5 | Como `admin`, abra **Auditoria** | Mensagem de serviço indisponível (503 rápido) e o painel com **"N aguardando entrega"** e a última falha |
| 6 | **Religue o terminal 1**. Clique em **"Entregar pendentes agora"** (ou espere a varredura) | Pendentes voltam a 0. Os registros aparecem **com a hora original** da leitura |
| 7 | `GET :8081/api/registros/integridade` com `X-Api-Key` (arquivo `docs/api.http`) | `integra: true` |
| 8 | (Opcional) Reinicie o monólito com `--saudecerta.auditoria.entrega=sincrona`, derrube o serviço e tente entrar | **Login 503**: é o "antes" que evitamos |
| 9 | `ArquiteturaTest` e `DespachanteDaAuditoriaTest` na IDE | A arquitetura como teste; a queda testada em milissegundos, sem rede |

---

## 8. Perguntas prováveis da banca

**"Isso não é só um monólito com um servicinho?"**
É, de propósito. A ADR 0001 escolheu o monólito modular pela equipe e pelo porte. O Projeto Final mostra que as fronteiras dele permitem extrair um serviço trocando uma implementação, sem reescrever os clientes. Extrair mais sem uma força que justifique seria custo sem benefício.

**"E se o despachante entregar duas vezes?"**
O serviço ignora o `eventoId` repetido (`ServicoDeAuditoriaTest.idempotente`). A entrega é "pelo menos uma vez" com destino idempotente, o que na prática equivale a "exatamente uma vez" na trilha.

**"E a ordem dos eventos?"**
Em operação normal, a caixa de saída é lida por `id` crescente, um lote por vez, numa única thread de entrega, e os eventos chegam na ordem. **Depois de uma falha a ordem de chegada pode inverter:** o lote que falhou espera a próxima tentativa, e um evento mais novo, se o serviço já voltou, pode passar na frente. Não escondemos isso. Cada registro carrega a hora real da operação (`quando`), e é por ela que a trilha deve ser lida. A ordem de chegada (`recebidoEm`) serve só para medir a defasagem.

**"Por que não Kafka?"**
Um único consumidor, cerca de 2 mil eventos por dia e uma equipe de três pessoas. O broker resolveria um problema que não temos e criaria um contêiner para operar. Mesmo com ele, precisaríamos da caixa de saída para não ter escrita dupla. Se aparecer um segundo consumidor (faturamento, BI), a caixa de saída passa a publicar no broker sem mudar os emissores.

**"A chave compartilhada é segura?"**
Para um único cliente numa rede interna, é o melhor custo/benefício. A comparação é em tempo constante e a chave vem de variável de ambiente no compose. Com um segundo cliente, migraríamos para OAuth2 *client credentials* (ADR 0013, "quando revisar").

**"O que acontece se o banco do monólito for perdido?"**
Os eventos ainda não entregues se perdem junto com as operações que os geraram: é a mesma unidade de backup. O monitoramento de `pendentes` e de `pendenteMaisAntigo` mostra o tamanho dessa janela (normalmente milissegundos).
