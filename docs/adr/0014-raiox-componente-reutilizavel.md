# ADR 0014 — Raio-X como componente reutilizável (starter Spring Boot) e build multimódulo

- **Situação:** aceita
- **Data:** 2026-12-22
- **Autores:** Equipe 04: Hyago Rodrigues, João Pedro Oliveira, Luiz Flávio Pinto
- **Missão:** PF-3

## Contexto

A missão PF-3 pede empacotar algo do projeto para ser usado por outra aplicação: um módulo Maven separado, com versão, de que o SaúdeCerta passe a depender, e um segundo projeto que use o mesmo componente. Com a extração do serviço de auditoria ([ADR 0013](0013-extracao-do-servico-de-auditoria.md)), passamos a ter duas aplicações Spring Boot que precisam da mesma observação das camadas.

O Raio-X estava preso ao monólito:

- o pacote `br.edu.ifpa.saudecerta` estava fixo na expressão do `@Aspect`;
- o controller lançava uma exceção do próprio SaúdeCerta;
- era ligado por `saudecerta.raio-x.ativo`.

## Opções consideradas

**Qual componente:**

1. **Raio-X** (`compartilhado.raiox`): transversal e sem regra de negócio. Já é útil no segundo projeto real (o serviço de auditoria).
2. Tratamento de erros (`compartilhado.erro`): acoplado às exceções do SaúdeCerta (`ConflitoException`, `MissaoPendenteException`...).
3. Validação de CPF: pequena e reutilizável, mas é um objeto de valor sem Spring; não exercita injeção de dependências.

**Como empacotar:**

- a. Copiar o código para o outro projeto.
- b. Módulo Maven no mesmo repositório, com versão própria, dentro de um *reactor* agregador.
- c. Repositório separado, publicado num registro de pacotes (GitHub Packages ou Maven Central).

## Decisão

**Raio-X (1), como módulo Maven com versão própria no mesmo repositório (b).**

- `componentes/raiox-spring-boot-starter`, versão **1.0.0**, pacote `br.edu.ifpa.raiox`.
- Uma `@AutoConfiguration` registrada em `META-INF/spring/...AutoConfiguration.imports`, ligada por `raiox.ativo=true`. Tudo é configurável por `raiox.*` (`RaioXPropriedades`), e o pacote-base e as camadas viram configuração.
- O pointcut passa a ser montado em tempo de execução: um `Advisor` programático no lugar do `@Aspect` de expressão fixa. Cada bean é `@ConditionalOnMissingBean`, então a aplicação pode substituir qualquer peça.
- **Consumidores:** o monólito (`raiox.ativo=${saudecerta.raio-x.ativo}`, mantendo compatível o comando do ROTEIRO) e o serviço de auditoria. Eles declaram a dependência pela coordenada `br.edu.ifpa:raiox-spring-boot-starter:1.0.0`, como fariam com uma biblioteca externa.
- Uma camada nova por padrão: `remoto → Integração`. Ela aparece no monólito quando a `TrilhaRemota` chama o serviço (modo síncrono).

A raiz do repositório virou um **POM agregador** (`packaging pom`), que só define a ordem do build: componente → serviço → monólito. Ele não é pai de ninguém: cada projeto mantém o seu `spring-boot-starter-parent` e a sua versão, e pode sair para outro repositório (opção c) sem mudar os consumidores.

### Versionamento (SemVer)

A interface pública do componente é formada pelas propriedades `raiox.*`, pelo cabeçalho `X-Raio-X`, pelo endpoint `GET {raiox.caminho}` e `/{id}` com o JSON de `Rastro`/`Passo`, e pelos tipos públicos `RaioXArmazem`, `Rastro` e `Passo`.

| Mudança | Versão |
|---|---|
| Correção sem mudar a interface pública | PATCH (1.0.1) |
| Propriedade, camada padrão ou campo JSON **novos** | MINOR (1.1.0) |
| Renomear ou remover propriedade, campo, cabeçalho ou caminho | MAJOR (2.0.0) |

## Custo e benefício

| | Copiar código | **Módulo no reactor** | Repositório e registro separados |
|---|---|---|---|
| Benefício principal | Nenhum custo de início | Uma versão, um lugar para corrigir, consumo pela coordenada Maven | Ciclo de vida totalmente independente |
| Custo de implementar | Baixo | Médio: autoconfiguração, propriedades, testes do starter | Alto: CI de publicação, credenciais do registro |
| Custo de manter | Alto: correções feitas duas vezes, cópias divergem | Baixo: `mvn install` na raiz | Médio: lançar versões, atualizar consumidores |
| Risco | Divergência silenciosa | Consumidores do mesmo repositório tendem a usar sempre a última versão | Atrito para uma equipe pequena |

## Consequências

- O ROTEIRO mudou: `mvn install` na raiz (compila e testa tudo, na ordem) e depois `mvn -pl monolito spring-boot:run`. O `mvn test` isolado no monólito exige o starter já instalado no repositório Maven local.
- O pacote `compartilhado.raiox` saiu do monólito, junto com a exceção no `ArquiteturaTest`: o controller do Raio-X agora vem de uma dependência.
- O starter não traz Spring Security. **Quem consome decide quem pode ler os rastros** (no monólito, qualquer usuário autenticado; no serviço, a rede interna). Isso está documentado no README do componente.
- Proxies CGLIB do Raio-X não se aplicam a classes de configuração nem a filtros. Por isso, nos dois projetos, essas classes ficam fora dos pacotes observados (`adaptador.config`, `config`, `seguranca`).

## Verificação

- `RaioXAutoConfigurationTest` (no starter): desligado por padrão, falha clara sem `raiox.pacote-base`, rastreia apresentação → aplicação numa aplicação de exemplo, camadas configuradas se somam às padrão.
- `ServicoDeAuditoriaTest.recebeEConsulta`: o cabeçalho `X-Raio-X` existe no segundo projeto.
- Os rastros do monólito em [`docs/medicoes-raio-x.md`](../medicoes-raio-x.md) foram coletados com o componente.
