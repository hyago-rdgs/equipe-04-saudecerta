# Documentação do SaúdeCerta — mapa

A documentação cresceu em três entregas (E1, E2, E3) e no Projeto Final. Este mapa diz **o que vale hoje** e onde está cada coisa.

## Comece por aqui

| Documento | Para quê |
|---|---|
| [`arquitetura.md`](arquitetura.md) | **Referência da arquitetura final**: C4 (contexto, contêineres, componentes), estilos por módulo, injeção de dependências, transversais |
| [`defesa.md`](defesa.md) | Defesa das decisões do Projeto Final: tradeoffs, custo/benefício, roteiro de demonstração |
| [`medicoes-raio-x.md`](medicoes-raio-x.md) | Medições antes/depois e experimento de queda do serviço |
| [`rastreabilidade.md`](rastreabilidade.md) | Requisito → decisão → componente → verificação, incluindo os requisitos novos |
| [`adr/`](adr/) | Registros de decisão (lista abaixo) |
| [`../componentes/raiox-spring-boot-starter/README.md`](../componentes/raiox-spring-boot-starter/README.md) | Componente reutilizável: interface, dependências, versionamento |
| [`../servico-auditoria/README.md`](../servico-auditoria/README.md) | Serviço extraído: API, contrato, configuração |
| [`raio-x.md`](raio-x.md) | Como ler o Raio-X |
| [`api.http`](api.http) | Chamadas prontas para a API dos dois processos |

Entregas anteriores, mantidas como histórico: [`visao.md`](visao.md) e [`requisitos.md`](requisitos.md) (E1), [`projeto-arquitetural.md`](projeto-arquitetural.md) e os documentos `01` a `04` (E2, projeto *antes* do código), [`testes-dos-casos-de-uso.md`](testes-dos-casos-de-uso.md) (E3).

## Decisões vigentes (ADRs)

As ADRs numeradas `0001`–`0014` descrevem o que está no código. As ADRs `ADR-001`–`ADR-006` são o **projeto da E2**, escrito antes da implementação. Algumas foram seguidas, outras substituídas. Nenhuma foi apagada: ADR substituída muda de situação, não some.

| ADR | Decisão | Situação |
|---|---|---|
| [0001](adr/0001-monolito-modular.md) | Monólito modular | Aceita, evoluída pela 0013 |
| [0002](adr/0002-hexagonal-onde-ha-regra.md) | Hexagonal onde há regra; camadas no resto | Aceita (a auditoria do monólito virou hexagonal no PF) |
| [0003](adr/0003-auditoria-sincrona.md) | Auditoria síncrona | **Substituída pela 0012** (ainda disponível por configuração) |
| [0004](adr/0004-controle-de-acesso-rbac.md) | RBAC por rota + regra de responsável no domínio | Aceita |
| [0005](adr/0005-autenticacao-jwt.md) | JWT sem estado | Aceita |
| [0006](adr/0006-banco-relacional.md) | Banco relacional | Aceita |
| [0007](adr/0007-agregacao-do-relatorio-de-consultas.md) – [0011](adr/0011-reservas-concorrentes.md) | Decisões da E3 (relatório, remarcação, prescrições, portal, reservas concorrentes) | Aceitas |
| [**0012**](adr/0012-auditoria-assincrona-caixa-de-saida.md) | **Auditoria assíncrona com caixa de saída transacional** (PF-2) | Aceita |
| [**0013**](adr/0013-extracao-do-servico-de-auditoria.md) | **Extração do serviço de auditoria**, falhas, contrato, segurança (PF-1) | Aceita |
| [**0014**](adr/0014-raiox-componente-reutilizavel.md) | **Raio-X como starter reutilizável** e build multimódulo (PF-3) | Aceita |

### Coerência entre o projeto da E2 e o código final

| ADR da E2 | O que propunha | O que o código faz | ADR vigente |
|---|---|---|---|
| [ADR-001](adr/ADR-001-monolito-modular-hexagonal.md) | Monólito modular hexagonal; fronteiras pelo Spring Modulith | Monólito modular; fronteiras pelo **ArchUnit** (`ArquiteturaTest`); hexagonal só onde há regra | 0001, 0002 |
| [ADR-002](adr/ADR-002-auditoria-assincrona-eventos.md) | Eventos + outbox (Spring Modulith) + hash encadeado | Outbox **próprio** (caixa de saída) + hash encadeado **no serviço extraído** | 0012, 0013 |
| [ADR-003](adr/ADR-003-autenticacao-sessao-rbac.md) | Sessão no servidor (Spring Session JDBC) | **JWT** sem estado | 0005, 0004 |
| [ADR-004](adr/ADR-004-concorrencia-marcacao.md) | Regra no domínio + índice único de "slot ativo" | Regra no domínio + controle de reservas concorrentes | 0011 |
| [ADR-005](adr/ADR-005-prontuario-somente-anexacao.md) | Prontuário somente-anexação, com adendos | Atendimento finalizado é imutável (RF12); adendos não implementados | 0002 (domínio `Atendimento`) |
| [ADR-006](adr/ADR-006-estrategia-persistencia.md) | *Schema* por módulo e Flyway | Um banco por processo; esquema gerado pelo Hibernate (`ddl-auto`); sem Flyway | 0006, 0013 |

**Lacunas assumidas:** Flyway e *schema* por módulo continuam como melhoria futura. Com o perfil `postgres`, o esquema é atualizado (`update`) e não versionado.

## Diagramas

- **Sistema final:** em Mermaid, dentro de [`arquitetura.md`](arquitetura.md), versionados como texto e revisáveis em *pull request*.
- **Projeção da E2:** em [`diagramas/`](diagramas/) (.drawio e PNG). Mostram a SPA em React e a sessão no servidor, que não foram adotadas.
