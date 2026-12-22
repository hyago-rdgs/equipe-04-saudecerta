# Raio-X das camadas

O Raio-X mostra, para cada requisição, por quais componentes ela passou e quanto tempo ficou em cada um. Ele aparece na barra escura no rodapé da interface.

Desde o Projeto Final, o Raio-X é um **componente reutilizável** (`componentes/raiox-spring-boot-starter`, versão 1.0.0, ADR 0014), usado pelo monólito e pelo serviço de auditoria. Interface, dependências e versionamento estão no [README do componente](../componentes/raiox-spring-boot-starter/README.md).

## Como funciona

1. `RaioXFilter` intercepta toda chamada a `/api/...`, cria um rastro e devolve o identificador no cabeçalho `X-Raio-X`.
2. `RaioXInterceptor` (AOP, ligado por um `Advisor` montado a partir da configuração) envolve os métodos dos componentes Spring e anota cada chamada no rastro. A camada é deduzida do nome do pacote: `web`, `aplicacao`, `persistencia` ou `remoto` (Integração).
3. A interface lê o cabeçalho e busca o rastro em `GET /api/raio-x/{id}`.

Os rastros ficam só em memória (os 60 mais recentes). No monólito, o componente é ligado por `saudecerta.raio-x.ativo` (que alimenta `raiox.ativo`).

## O que observar

- Uma leitura simples (`GET /api/pacientes`) desce Apresentação → Aplicação → Persistência.
- Uma operação de negócio (`POST /api/consultas`) visita vários módulos: agenda, cadastro, auditoria.
- Uma requisição recusada por permissão (403) não mostra nenhum passo: ela foi barrada pelos filtros de segurança antes de chegar ao controller.
- O domínio (`Consulta`, `Atendimento`) nunca aparece. Por quê?
- Com `saudecerta.auditoria.entrega=sincrona` e `destino=remoto`, a leitura de prontuário ganha um passo na faixa **Integração** (`TrilhaRemota.entregar`), que domina o tempo da requisição. Com a entrega assíncrona (padrão), só aparece `CaixaDeSaidaJpa.guardar`. Medições em [`medicoes-raio-x.md`](medicoes-raio-x.md).
- O serviço de auditoria também devolve `X-Raio-X`: `GET http://localhost:8081/api/raio-x`.

## Para discutir

- O Raio-X não exigiu alterar nenhuma classe de negócio. Que princípio permite isso?
- Ele tem custo: mede e guarda dados a cada chamada. Desligue com `saudecerta.raio-x.ativo=false` e compare os tempos. Você deixaria ligado em produção?
- Qualquer usuário autenticado lê os rastros de todos. Que informação isso expõe? Como você restringiria?
