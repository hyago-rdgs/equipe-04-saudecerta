# ADR 0012 — Auditoria assíncrona com caixa de saída transacional

- **Situação:** aceita (substitui a [ADR 0003](0003-auditoria-sincrona.md); implementa o princípio da [ADR-002](ADR-002-auditoria-assincrona-eventos.md) da E2 sem o Spring Modulith)
- **Data:** 2026-12-22
- **Autores:** Equipe 04: Hyago Rodrigues, João Pedro Oliveira, Luiz Flávio Pinto
- **Missão:** PF-2

## Contexto

Na ADR 0003, cada operação auditada esperava a gravação da trilha. Dois requisitos puxam em direções opostas:

- **RNF02:** todo acesso ao prontuário fica registrado. Nenhum acesso pode ficar sem registro.
- **RNF06:** abrir o prontuário leva menos de 2 s. Além disso, a clínica precisa continuar atendendo (RNF07).

Enquanto a trilha morava no mesmo banco, a escrita síncrona custava pouco: mediana de 4,6 ms por leitura de prontuário. A extração do serviço de auditoria ([ADR 0013](0013-extracao-do-servico-de-auditoria.md)) muda esse quadro. Com a entrega síncrona, cada leitura passa a fazer uma chamada HTTP antes de responder. Medimos isso com o Raio-X (tabela abaixo):

- a mediana do custo da auditoria subiu para **25,8 ms**;
- com o serviço fora do ar, **nem o login funcionava**, porque o login também é auditado e respondia 503.

A pergunta da missão é: **e se o processo cair entre a operação e a gravação do evento?**

## Opções consideradas

1. **Manter síncrona** (ADR 0003): a requisição espera a trilha, local ou remota.
2. **Evento em memória após o commit** (`@TransactionalEventListener` + `@Async`, "dispara e esquece").
3. **Caixa de saída transacional** (*transactional outbox*) própria. O evento é gravado numa tabela do monólito, na mesma transação da operação. Um despachante em segundo plano entrega a tabela à trilha, com novas tentativas.
4. **Spring Modulith Event Publication Registry**, a proposta da ADR-002 na E2.
5. **Broker de mensagens** (RabbitMQ/Kafka) entre o monólito e o serviço.

## Decisão

**Opção 3.** O comportamento síncrono (opção 1) continua disponível por configuração (`saudecerta.auditoria.entrega=sincrona`). Ele serve para as medições e para quem preferir a falha rápida.

Como funciona (`monolito/.../auditoria`):

| Peça | Papel |
|---|---|
| `AuditoriaAssincrona` (aplicação) | Implementa a mesma porta `Auditoria`. Grava um `EventoPendente` na caixa de saída. `registrar` usa `REQUIRES_NEW`: a tentativa fica registrada mesmo com rollback, como na 0003. `registrarNaTransacaoAtual` usa `MANDATORY`: tudo ou nada. |
| `EventoPendente`, `PoliticaDeNovasTentativas` (domínio) | `eventoId` único e hora da operação carimbada ao enfileirar. Espera exponencial de 2 s até o teto de 5 min, sem desistir. |
| `CaixaDeSaida` (porta) / `CaixaDeSaidaJpa` (adaptador) | Tabela `auditoria_caixa_de_saida` no banco do monólito. |
| `DespachanteDaAuditoria` (aplicação) | Lê lotes vencidos em ordem de chegada, entrega pela porta `TrilhaDeAuditoria` e remove da caixa só depois da confirmação. Em caso de falha, reagenda o lote. |
| `DisparoAutomaticoDaAuditoria` | Dois gatilhos, uma única thread: logo após o commit (baixa latência) e uma varredura a cada 5 s (reentrega e recuperação após queda). |

**Por que não a opção 4 (ADR-002)?** O princípio é o mesmo: o evento é gravado na transação da operação. Mas o *registry* do Modulith entrega a *listeners* dentro do processo. Para chegar a outro processo, ele exige a "externalização" para um broker. Nós precisamos entregar via HTTP a um serviço, com espera exponencial e um painel de situação próprio. A caixa de saída própria custa uma tabela e cerca de 150 linhas, sem dependência nova, e cada passo fica visível no Raio-X e nos testes. A ADR-002 previa este momento ("No PF, se o Prontuário for extraído...").

**Por que não a opção 2?** Ela perde o evento se o processo cair entre o commit e a gravação. Isso viola o RNF02 exatamente no cenário da pergunta.

**Por que não a opção 5?** Um broker é mais um contêiner para operar, e publicar direto nele tem o problema da escrita dupla: o banco grava e o broker não, ou o contrário. Para não perder eventos, ainda precisaríamos da caixa de saída. Com um único consumidor e cerca de 2 mil eventos por dia, o broker não paga o seu custo.

## O que acontece em cada queda

| Momento da queda | O que acontece | Perde evento? |
|---|---|---|
| Antes do commit da operação | Operação e evento sofrem rollback juntos (`MANDATORY`); a tentativa com `REQUIRES_NEW` já foi gravada | Não |
| **Depois do commit, antes da entrega** (a pergunta da missão) | O evento está na tabela; a varredura o entrega quando o processo voltar | **Não** |
| Durante a entrega: o serviço gravou, o monólito não removeu da caixa | O evento é reenviado; o serviço o descarta pelo `eventoId` (idempotência) | Não, e não duplica |
| Serviço de auditoria fora do ar | Lote reagendado com espera crescente; operações clínicas seguem normalmente | Não |
| **Perda do banco do monólito** (disco, backup antigo) | Os eventos não entregues somem junto com as operações que os geraram | **Sim**: mitigado por backup do banco e pelo monitoramento de `pendentes` |

## O que se perde (o preço da decisão)

- **A trilha passa a ser eventual.** Medimos a defasagem entre a operação e a chegada ao serviço: mediana de 28 ms e máximo de 45 ms em operação normal. Com o serviço fora do ar por cerca de 19 s, a defasagem máxima foi de 18,8 s. O RNF02 tolera até 1 minuto (E1); acima disso, quem decide é o operador, olhando `GET /api/auditoria/situacao`.
- **Entrega "pelo menos uma vez".** Duplicatas são possíveis, por isso todo destino precisa ser idempotente pelo `eventoId`. A `TrilhaLocal` e o serviço são.
- **Mais uma peça para operar:** a caixa de saída cresce enquanto o serviço estiver fora, e precisa de monitoramento (`pendentes`, `pendenteMaisAntigo`).
- **A consulta da trilha depende do serviço.** Os eventos novos ficam guardados, mas a leitura de registros antigos não tem reserva: responde 503.
- **`registrar` (`REQUIRES_NEW`) continua usando uma segunda conexão**, como na 0003. Ela fica mais curta: um `INSERT` pequeno.

## Medições (Raio-X)

Leitura de prontuário (`GET /api/pacientes/2/prontuario`) com os dois processos reais em `java -jar`, H2 em memória, 15 requisições de aquecimento e 60 amostras por modo. "Auditoria" é o tempo do passo `Auditoria*.registrar` dentro do rastro. Método e dados completos em [`docs/medicoes-raio-x.md`](../medicoes-raio-x.md).

| Modo | Auditoria, mediana | Auditoria, p95 | Requisição, mediana | Requisição, p95 |
|---|---:|---:|---:|---:|
| A. Síncrona, trilha local (**antes**, ADR 0003) | 4,57 ms | 6,73 ms | 20,12 ms | 27,43 ms |
| B. Síncrona, serviço remoto | 25,78 ms | 40,04 ms | 40,34 ms | 54,98 ms |
| C. Assíncrona, serviço remoto (**depois**) | **2,83 ms** | 4,63 ms | **17,52 ms** | 27,85 ms |
| D. Assíncrona, trilha local | 2,83 ms | 5,98 ms | 18,30 ms | 26,77 ms |

## Custo e benefício

| | Síncrona (0003) | Evento em memória | **Caixa de saída** | Broker |
|---|---|---|---|---|
| Benefício principal | Trilha sempre atual | Mais rápido de fazer | Não perde evento e tira o serviço do caminho crítico | Desacopla N consumidores |
| Custo de implementar | Nenhum (já existia) | Baixo | Médio: 1 tabela, 1 despachante, testes | Alto: contêiner, cliente, caixa de saída mesmo assim |
| Custo de manter | Baixo | Baixo | Monitorar `pendentes` | Operar o broker |
| Latência por operação, com serviço remoto | +21 ms (B − A) | ~0 | **−1,7 ms vs. A** | ~0 |
| Serviço de auditoria fora do ar | **Clínica para** (até o login dá 503) | Eventos perdidos | **Clínica segue; eventos esperam** | Eventos esperam no broker |
| Risco | Disponibilidade | RNF02 violado | Defasagem; duplicatas (tratadas) | Complexidade operacional |

## Consequências

- Nenhum módulo que audita mudou: agenda, prontuário, cadastro e segurança continuam chamando `Auditoria.registrar(...)`. A troca é feita na montagem (DI por `@ConditionalOnProperty`).
- Os testes de integração que leem a trilha passaram a forçar a entrega (`despachante.despacharPendentes()`), porque a trilha agora é eventual. Esse foi o único ajuste em teste existente.
- Se surgirem outros consumidores dos eventos (faturamento, BI), reavaliar o broker (opção 5): a caixa de saída passa a alimentá-lo, sem mudar os emissores.

## Verificação

- `EventoPendenteTest`, `PoliticaDeNovasTentativasTest`: regras de domínio da caixa de saída.
- `DespachanteDaAuditoriaTest`: entrega em lotes, serviço fora do ar sem perda, espera crescente, reentrega sem duplicar, hora original preservada.
- `AuditoriaAssincronaTest`: o registro chega à trilha sozinho, fora da requisição. Com o serviço fora do ar, a clínica responde 200, os eventos ficam pendentes e a consulta da trilha responde 503.
- `FluxoDaClinicaTest`: os 16 cenários anteriores continuam verdes.
