# Arquitetura do SaúdeCerta — versão final (Projeto Final)

Este é o documento de referência da arquitetura **como ela está no código** da branch final. Os diagramas usam Mermaid: o GitHub, o IntelliJ e o VS Code (com extensão) os desenham a partir do texto. O mapa de todos os documentos e a relação com as entregas anteriores estão em [`docs/README.md`](README.md).

Em uma frase: **um monólito modular com um serviço satélite de auditoria.** Os módulos clínicos continuam num único processo. A trilha de auditoria saiu para um serviço com processo, banco e API próprios, e recebe os eventos de forma assíncrona por uma caixa de saída transacional. O Raio-X, a ferramenta de observação das camadas, virou um componente reutilizável usado pelos dois processos.

## 1. Contexto (C4 nível 1)

```mermaid
flowchart LR
    rec([Recepcionista]) --> sis
    pro([Profissional de saúde]) --> sis
    adm([Administrador]) --> sis
    pac([Paciente<br/>portal]) --> sis
    sis[[SaúdeCerta<br/>agenda, atendimento, prontuário<br/>e trilha de auditoria da clínica]]
    sis -.-> fut[Faturamento, laboratórios, telemedicina<br/><i>futuros, fora do escopo</i>]
```

Os quatro perfis usam a mesma API REST pela interface web. Visto de fora, o serviço de auditoria é parte do sistema SaúdeCerta: nenhum usuário fala com ele diretamente.

## 2. Contêineres (C4 nível 2)

```mermaid
flowchart TB
    nav[Navegador<br/>HTML, CSS, JavaScript]
    mono[Monólito SaúdeCerta · processo 1 · porta 8080<br/>Spring Boot · API REST + interface<br/>cadastro, agenda, prontuário, painel, segurança, auditoria-cliente]
    aud[Serviço de Auditoria · processo 2 · porta 8081<br/>Spring Boot · API REST<br/>recebe eventos, hash encadeado, consulta e integridade]
    bd1[(Banco do monólito<br/>H2 / PostgreSQL saudecerta<br/>dados clínicos + caixa de saída)]
    bd2[(Banco da auditoria<br/>H2 / PostgreSQL auditoria<br/>registro)]
    nav -->|HTTPS + JSON · token JWT| mono
    mono -->|JDBC| bd1
    mono -->|REST + JSON em lote · X-Api-Key<br/>timeout 0,5 s / 2 s · fora da requisição do usuário| aud
    aud -->|JDBC| bd2
```

| Contêiner | Tecnologia | Responsabilidade | Decisão |
|---|---|---|---|
| Monólito | Java 17, Spring Boot 3.5, Web, Data JPA, Security (JWT) | Todos os casos de uso clínicos; serve a interface; enfileira e despacha os eventos de auditoria | ADR 0001, 0012 |
| Serviço de Auditoria | Java 17, Spring Boot 3.5, Web, Data JPA, Actuator | Guardar a trilha (imutável, com hash encadeado), responder consultas e verificar a integridade | ADR 0013 |
| Banco do monólito | H2 em memória (padrão) ou PostgreSQL `banco` | Dados clínicos e a tabela `auditoria_caixa_de_saida` | ADR 0006, 0012 |
| Banco da auditoria | H2 em memória (padrão) ou PostgreSQL `banco-auditoria` | Só a trilha. Nenhum outro processo acessa. | ADR 0013 |

**O que acontece se o serviço cair:** a clínica continua atendendo, os eventos esperam na caixa de saída e são entregues quando ele volta. Só a *consulta* da trilha falha (503 rápido). Detalhes e medições: ADR 0013 e [`medicoes-raio-x.md`](medicoes-raio-x.md).

**Como subir os dois:** `mvn install` na raiz e depois os dois `java -jar` (ou `mvn -pl ... spring-boot:run`), ou ainda `docker compose --profile completo up --build`. Veja o [README](../README.md).

## 3. Componentes (C4 nível 3)

### 3.1 Módulos do monólito

```mermaid
flowchart TB
    painel --> agenda
    painel --> cadastro
    prontuario --> agenda
    prontuario --> cadastro
    prontuario --> auditoria
    agenda --> cadastro
    agenda --> auditoria
    cadastro --> auditoria
    seguranca --> auditoria
    auditoria -. REST .-> svc[[Serviço de Auditoria]]
```

Regras do monólito modular (ADR 0001), verificadas pelo `ArquiteturaTest`:

- cada pacote de primeiro nível é um módulo;
- um módulo só usa o pacote `api` do outro (`CadastroFachada`, `AgendaFachada`, `Auditoria`, `UsuarioLogado`);
- não há chave estrangeira JPA entre módulos, nem dependência circular;
- **novo:** só o módulo de auditoria fala HTTP com outro serviço (`quem_audita_nao_sabe_onde_a_trilha_mora`).

Essas regras tornaram a extração da auditoria uma **troca de implementação**: nenhum dos quatro módulos que auditam mudou uma linha.

### 3.2 Módulo `auditoria` do monólito (hexagonal)

```mermaid
flowchart TB
    clientes[Agenda · Prontuário · Cadastro · Segurança<br/>outros módulos] -->|chamam| porta1{{Auditoria · porta de entrada, pacote api}}
    porta1 -.->|entrega=assincrona · padrão| assin[AuditoriaAssincrona]
    porta1 -.->|entrega=sincrona| sinc[AuditoriaSincrona]
    assin -->|grava EventoPendente na transação da operação| caixa{{CaixaDeSaida · porta}}
    disp[DisparoAutomaticoDaAuditoria<br/>após o commit + varredura a cada 5 s] --> desp[DespachanteDaAuditoria<br/>EventoPendente + PoliticaDeNovasTentativas · domínio]
    desp -->|lê lotes, remove entregues, reagenda falhas| caixa
    desp -->|entrega o lote| trilha{{TrilhaDeAuditoria · porta}}
    sinc -->|entrega na hora| trilha
    web[AuditoriaController<br/>/api/auditoria · /situacao · /despacho] --> cons[ConsultaDaAuditoria] --> trilha
    caixa -.- jpa[CaixaDeSaidaJpa<br/>tabela no banco do monólito]
    trilha -.-|destino=local| local[TrilhaLocal<br/>tabela registro_auditoria]
    trilha -.-|destino=remoto| remota[TrilhaRemota · HTTP] --> svc[[Serviço de Auditoria]]
```

### 3.3 Serviço de Auditoria (camadas)

```mermaid
flowchart TB
    filtro[seguranca · ChaveDeAcessoFilter<br/>X-Api-Key] --> web[web · RegistroController<br/>POST /api/eventos · GET /api/registros · GET /api/registros/integridade]
    web --> app[aplicacao · TrilhaService<br/>receber idempotente, consultar, verificar integridade]
    app --> modelo[modelo · Registro, Encadeamento<br/>SHA-256 encadeado]
    app --> pers[persistencia · RegistroRepository]
    pers --> bd[(banco da auditoria)]
```

Um serviço pequeno com uma única responsabilidade não precisa de hexagonal (ADR 0002: "hexagonal onde há regra"). A única regra, o encadeamento, está isolada em `Encadeamento` e tem teste próprio.

### 3.4 Componente reutilizável: `raiox-spring-boot-starter` 1.0.0

```mermaid
flowchart LR
    starter[[raiox-spring-boot-starter 1.0.0<br/>RaioXAutoConfiguration · RaioXFilter<br/>RaioXInterceptor · RaioXController]]
    mono[Monólito<br/>raiox.pacote-base=br.edu.ifpa.saudecerta] -->|depende de| starter
    aud[Serviço de Auditoria<br/>raiox.pacote-base=br.edu.ifpa.servicoauditoria] -->|depende de| starter
```

Interface, dependências e versionamento estão no [README do componente](../componentes/raiox-spring-boot-starter/README.md) e na ADR 0014.

## 4. Dentro de um módulo: dois estilos

- **Camadas** (`cadastro`, `painel`, `seguranca` e o serviço de auditoria): `web → aplicacao → persistencia`, com a entidade JPA como modelo. Simples e suficiente.
- **Hexagonal** (`agenda`, `prontuario` e, agora, `auditoria`): domínio puro, casos de uso que falam com o mundo por portas, adaptadores que as implementam. As dependências apontam para dentro. O custo é o mapeamento domínio ⇄ JPA (`EventoPendente` ⇄ `EventoPendenteJpa`). A comparação está na ADR 0002.

## 5. Injeção de dependências: onde ela trabalha

Toda dependência entra pelo construtor (nenhum `@Autowired` em campo no código de produção). A injeção de dependências é o que permite trocar peças sem tocar em quem as usa:

| Ponto de variação | Interface | Implementações | Quem escolhe |
|---|---|---|---|
| Modo de entrega da auditoria | `Auditoria` | `AuditoriaAssincrona` (padrão), `AuditoriaSincrona` | `saudecerta.auditoria.entrega` + `@ConditionalOnProperty` |
| Onde a trilha mora | `TrilhaDeAuditoria` | `TrilhaLocal` (padrão), `TrilhaRemota` | `saudecerta.auditoria.destino`; a remota é montada em `ClienteDoServicoDeAuditoria` (timeouts, chave) |
| Caixa de saída | `CaixaDeSaida` | `CaixaDeSaidaJpa`; `CaixaDeSaidaEmMemoria` nos testes | Spring / o próprio teste |
| Persistência da agenda e do prontuário | `ConsultaRepositorio`, `AtendimentoRepositorio` | Adaptadores JPA; dublês em memória nos testes | Spring / o próprio teste |
| Tempo | `Clock` | `systemDefaultZone()`; `Clock.fixed` e `RelogioAjustavel` nos testes | `RelogioConfig` |
| Política de novas tentativas | `PoliticaDeNovasTentativas` (domínio, sem anotação) | Uma, com valores da configuração | `ConfiguracaoDaAuditoria` (`@Bean`) |
| Peças do Raio-X | `RaioXArmazem`, `RaioXFilter`, `RaioXController` | As do starter, ou as da aplicação | `@ConditionalOnMissingBean` no starter |

Efeito prático: o `DespachanteDaAuditoriaTest` testa entrega, queda, espera exponencial e reentrega **sem Spring, sem banco e sem rede**, só com dublês das portas e um relógio controlado.

## 6. Transversais

| Preocupação | Solução | Onde |
|---|---|---|
| Autenticação | Token JWT assinado (HS256), sem sessão no servidor | `seguranca`, ADR 0005 |
| Autorização | Perfis (RBAC) por rota + regra de "profissional responsável" no domínio | `SecurityConfig`, `Atendimento`, ADR 0004 |
| Autenticação entre serviços | Segredo compartilhado `X-Api-Key`, comparação em tempo constante | `ChaveDeAcessoFilter`, ADR 0013 |
| Auditoria | **Assíncrona**, caixa de saída transacional + despacho com nova tentativa; trilha no serviço, com hash encadeado | `auditoria`, `servico-auditoria`, ADRs 0012 e 0013 |
| Falha de dependência remota | Timeout curto + nova tentativa (escrita) / falha rápida 503 (leitura) | `TrilhaRemota`, `TratadorDeErros`, ADR 0013 |
| Erros | Problem Details (RFC 9457) em um único ponto, nos dois processos | `TratadorDeErros` |
| Tempo | `Clock` injetado | `RelogioConfig` |
| Observação das camadas | Starter Raio-X (AOP + filtro HTTP), nos dois processos | `componentes/raiox-spring-boot-starter`, ADR 0014, `docs/raio-x.md` |
| Saúde do processo | Actuator `/actuator/health` no serviço | `servico-auditoria` |

## 7. Como a arquitetura é protegida

- `ArquiteturaTest` (ArchUnit, 12 regras) transforma as regras acima em testes. Importar a classe errada quebra o build e a mensagem diz qual regra e em qual linha.
- Os testes do serviço e do starter rodam no mesmo `mvn install` da raiz: 96 testes no total (5 do starter, 8 do serviço, 83 do monólito).
- As medições de desempenho e de queda estão em [`medicoes-raio-x.md`](medicoes-raio-x.md), com o método para repetir.
