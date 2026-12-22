# raiox-spring-boot-starter

**Versão 1.0.0** · `br.edu.ifpa:raiox-spring-boot-starter` · Java 17+ · Spring Boot 3.5

Mostra, para cada requisição HTTP, por quais camadas da aplicação ela passou (apresentação, aplicação, persistência, integração) e quanto tempo ficou em cada componente. Nasceu dentro do SaúdeCerta e foi extraído como componente reutilizável no Projeto Final ([ADR 0014](../../docs/adr/0014-raiox-componente-reutilizavel.md)).

Quem usa hoje:

- `monolito/` (SaúdeCerta), com `raiox.pacote-base=br.edu.ifpa.saudecerta`;
- `servico-auditoria/`, com `raiox.pacote-base=br.edu.ifpa.servicoauditoria`.

## Como usar

1. Dependência:

```xml
<dependency>
    <groupId>br.edu.ifpa</groupId>
    <artifactId>raiox-spring-boot-starter</artifactId>
    <version>1.0.0</version>
</dependency>
```

2. Configuração mínima (`application.properties`):

```properties
raiox.ativo=true
raiox.pacote-base=br.com.minhaempresa.minhaapp
```

3. Faça qualquer chamada a `/api/...`. A resposta traz o cabeçalho `X-Raio-X: <id>`. O rastro fica em `GET /api/raio-x/<id>`.

Nenhuma classe da aplicação precisa mudar: os componentes são encontrados pelo **nome do pacote** e interceptados por AOP.

## Interface pública

O que está aqui é coberto pelo versionamento: mudar qualquer item de forma incompatível exige uma nova versão MAJOR.

### Propriedades (`raiox.*`)

| Propriedade | Padrão | Significado |
|---|---|---|
| `raiox.ativo` | `false` | Liga o componente. Desligado, **nenhum** bean é criado. |
| `raiox.pacote-base` | — (obrigatória se ativo) | Pacote raiz observado. Sem ela, a aplicação não sobe e a mensagem explica o motivo. |
| `raiox.prefixo` | `/api/` | Só requisições cujo caminho começa com este prefixo são rastreadas. |
| `raiox.caminho` | `/api/raio-x` | Onde o endpoint de consulta fica exposto. |
| `raiox.limite` | `60` | Quantos rastros ficam em memória. |
| `raiox.camadas.<segmento>` | `web=Apresentação`, `aplicacao=Aplicação`, `persistencia=Persistência`, `remoto=Integração` | Segmento de pacote → nome da camada. Vence o primeiro que casar. Entradas configuradas **se somam** às padrão. |
| `raiox.camada-padrao` | `Infraestrutura` | Nome usado quando nenhum segmento casa. |

### HTTP

| Item | Formato |
|---|---|
| Cabeçalho de resposta | `X-Raio-X: <id de 8 caracteres>` |
| `GET {raiox.caminho}` | Lista dos rastros recentes |
| `GET {raiox.caminho}/{id}` | Um rastro (`404` se já saiu da memória) |

```json
{
  "id": "1f3a9c2b", "metodo": "GET", "caminho": "/api/pacientes/2/prontuario",
  "quando": "2026-12-22T18:40:01.123", "status": 200, "duracaoMs": 17.52,
  "passos": [
    { "ordem": 1, "profundidade": 0, "camada": "Apresentação", "componente": "ProntuarioController", "operacao": "doPaciente", "duracaoMs": 11.07 },
    { "ordem": 2, "profundidade": 1, "camada": "Aplicação", "componente": "ProntuarioService", "operacao": "doPaciente", "duracaoMs": 10.89 }
  ]
}
```

### Tipos Java públicos

`RaioXPropriedades`, `RaioXArmazem`, `Rastro`, `Passo`, `RaioXFilter`, `RaioXInterceptor`, `RaioXController`, `RaioXAutoConfiguration`.

### Pontos de extensão

Cada bean da autoconfiguração é `@ConditionalOnMissingBean`. Declare o seu próprio `RaioXArmazem` (por exemplo, um que grave em arquivo), `RaioXFilter`, `RaioXController` ou um bean chamado `raioXAdvisor`, e o do starter sai de cena.

## Dependências

| Dependência | Escopo | Por quê |
|---|---|---|
| `spring-boot-autoconfigure` | compile | Autoconfiguração e propriedades |
| `spring-boot-starter-aop` (AspectJ) | compile | Pointcut por expressão |
| `spring-webmvc`, `jakarta.servlet-api`, `jackson-databind` | **provided** | A aplicação web já os tem; o starter não impõe versões |
| Spring Data | opcional | Se estiver no classpath, chamadas a repositórios também são rastreadas |

Requer uma aplicação **servlet** (`@ConditionalOnWebApplication(type = SERVLET)`). Em WebFlux, o starter fica inativo.

## Segurança: decisão de quem consome

O starter **não** protege o endpoint de rastros. Os rastros revelam nomes de classes, caminhos e tempos. Decida na aplicação quem pode lê-los, por exemplo com uma regra do Spring Security para `raiox.caminho`, e **não ligue em produção** sem essa regra. No SaúdeCerta, só usuários autenticados leem. No serviço de auditoria, o endpoint fica aberto (sem a chave), o que só é aceitável porque o serviço não é exposto fora da rede interna.

## Custo

Cada método interceptado paga duas leituras de `System.nanoTime()` e uma inserção em lista. Fora de uma requisição HTTP, por exemplo numa tarefa agendada, o interceptador só repassa a chamada.

## Versionamento

[SemVer](https://semver.org/lang/pt-BR/):

| Mudança | Versão |
|---|---|
| Correção sem alterar a interface pública | PATCH, ex.: 1.0.1 |
| Propriedade, camada padrão ou campo JSON novos | MINOR, ex.: 1.1.0 |
| Renomear ou remover propriedade, campo, cabeçalho ou caminho | MAJOR, ex.: 2.0.0 |

Os consumidores fixam a versão no próprio `pom.xml` (`<raiox.version>`). Atualizar o componente não atualiza ninguém sem querer.

### Histórico

- **1.0.0** (2026-12-22): extraído do SaúdeCerta. Pacote-base e camadas configuráveis; camada `Integração`; endpoint devolve 404 em vez de exceção da aplicação.

## Build e testes

```sh
mvn -f componentes/raiox-spring-boot-starter install
```

`RaioXAutoConfigurationTest` sobe uma aplicação web de exemplo com o starter e verifica: desligado por padrão, falha clara sem `pacote-base`, rastro com as camadas certas e camadas configuradas somadas às padrão.
