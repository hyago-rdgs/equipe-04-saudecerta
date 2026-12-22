# Desenvolvimento de Aplicações Multicamadas

Repositório utilizado para avaliação e acompanhamento das atividades práticas desenvolvidas durante a disciplina **Desenvolvimento de Aplicações Multicamadas**, ministrada pelo professor **Márcio Goes**.

## Estrutura do repositório

```text
.
├── pom.xml                                   # Agregador Maven: compila e testa tudo na ordem certa
├── componentes/
│   └── raiox-spring-boot-starter/            # Componente reutilizável (PF-3): Raio-X das camadas, v1.0.0
├── servico-auditoria/                        # Serviço extraído (PF-1): processo, banco e API próprios, porta 8081
├── monolito/                                 # SaúdeCerta: monólito modular, porta 8080
├── docs/                                     # Documentação (comece por docs/README.md)
├── docker-compose.yml                        # Dois bancos PostgreSQL e, no perfil "completo", os dois processos
├── ROTEIRO.md                                # Roteiro de uso e estudo do sistema
└── MISSOES.md                                # Missões E3 e PF
```

## Como rodar

Requisitos: JDK 17+ e Maven 3.9+.

```sh
mvn install                                        # compila e testa os três projetos (96 testes)

# Só o monólito (trilha de auditoria no próprio banco):
mvn -pl monolito spring-boot:run                   # http://localhost:8080

# Os dois processos (arquitetura final), em dois terminais:
java -jar servico-auditoria/target/servico-auditoria-1.0.0.jar                         # http://localhost:8081
java -jar monolito/target/saudecerta-1.0.0.jar --saudecerta.auditoria.destino=remoto   # http://localhost:8080

# Ou tudo em contêineres, com um PostgreSQL para cada processo:
docker compose --profile completo up --build
```

Usuários de demonstração (senha `saude123`): `recepcao`, `ana`, `rafael`, `admin`, `joana`.

## Projeto Final: o que foi entregue

| Entrega | Onde |
|---|---|
| Serviço de Auditoria extraído, com API e banco próprios | [`servico-auditoria/`](servico-auditoria/README.md) · [ADR 0013](docs/adr/0013-extracao-do-servico-de-auditoria.md) |
| Auditoria assíncrona de acesso ao prontuário (caixa de saída transacional) | `monolito/.../auditoria` · [ADR 0012](docs/adr/0012-auditoria-assincrona-caixa-de-saida.md) |
| Componente reutilizável e injeção de dependências | [`componentes/raiox-spring-boot-starter/`](componentes/raiox-spring-boot-starter/README.md) · [ADR 0014](docs/adr/0014-raiox-componente-reutilizavel.md) · [arquitetura §5](docs/arquitetura.md#5-injeção-de-dependências-onde-ela-trabalha) |
| Documentação consolidada | [`docs/README.md`](docs/README.md) · [`docs/arquitetura.md`](docs/arquitetura.md) · [`docs/rastreabilidade.md`](docs/rastreabilidade.md) |
| Medições antes/depois e queda do serviço | [`docs/medicoes-raio-x.md`](docs/medicoes-raio-x.md) |
| Defesa: tradeoffs, custo/benefício, roteiro de demonstração | [`docs/defesa.md`](docs/defesa.md) · PDF: [`docs/entrega-final-saudecerta.pdf`](docs/entrega-final-saudecerta.pdf) |

## Integrantes

| Integrante | GitHub |
|---|---|
| Hyago Fernando F. Rodrigues | [@hyago-rdgs](https://github.com/hyago-rdgs) |
| João Pedro Oliveira | [@DesenvolvedorJJ](https://github.com/DesenvolvedorJJ) |
| Luiz Flávio de Oliveira Pinto | [@LuizFlavioPinto](https://github.com/LuizFlavioPinto) |

## Objetivo

Centralizar e organizar as implementações desenvolvidas ao longo da disciplina, documentando as atividades e mantendo o histórico de desenvolvimento do projeto para fins de avaliação acadêmica.
