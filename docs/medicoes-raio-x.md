# Medições antes e depois (Raio-X) — Projeto Final

Este documento registra as medições exigidas pela missão PF-2 e os experimentos de queda da PF-1. Todos os números foram coletados em **2026-12-22**, com os dois processos reais rodando (`java -jar`), e não em testes simulados.

## Ambiente e método

- Windows 11, JDK 17.0.18, Spring Boot 3.5.16, H2 em memória nos dois processos, os dois na mesma máquina (rede *loopback*).
- Monólito: `java -jar monolito/target/saudecerta-1.0.0.jar` com os parâmetros de cada modo. Serviço: `java -jar servico-auditoria/target/servico-auditoria-1.0.0.jar`.
- Requisição medida: `GET /api/pacientes/2/prontuario`, como `ana`. É a operação mais sensível do RNF02 (gera `PRONTUARIO_LIDO`).
- 15 requisições de aquecimento descartadas e **60 amostras** por modo. O monólito foi reiniciado entre os modos.
- Cada valor vem do rastro do Raio-X da própria requisição (`GET /api/raio-x/{id}`):
  - **Requisição** é a duração total medida pelo `RaioXFilter`;
  - **Auditoria** é a duração do passo `AuditoriaSincrona.registrar` ou `AuditoriaAssincrona.registrar`.
- Script de coleta: um Python simples com `urllib` (login, 75 leituras, coleta dos rastros, mediana e p95).

## Resultados

| Modo | Configuração | Auditoria, mediana | Auditoria, p95 | Requisição, mediana | Requisição, p95 |
|---|---|---:|---:|---:|---:|
| **A — antes** (ADR 0003) | `entrega=sincrona`, `destino=local` | 4,57 ms | 6,73 ms | 20,12 ms | 27,43 ms |
| B | `entrega=sincrona`, `destino=remoto` | 25,78 ms | 40,04 ms | 40,34 ms | 54,98 ms |
| **C — depois** (ADRs 0012 e 0013) | `entrega=assincrona`, `destino=remoto` | **2,83 ms** | 4,63 ms | **17,52 ms** | 27,85 ms |
| D | `entrega=assincrona`, `destino=local` | 2,83 ms | 5,98 ms | 18,30 ms | 26,77 ms |

### Como cada modo aparece no Raio-X

**A — síncrona, local:** a gravação da trilha acontece dentro da requisição.

```
Apresentação  ProntuarioController.doPaciente
  Aplicação     ProntuarioService.doPaciente
    ...
    Aplicação     AuditoriaSincrona.registrar            7,89 ms
      Persistência  TrilhaLocal.entregar                 6,89 ms
        Persistência  RegistroDeAuditoriaJpaRepository.eventoIdsJaGravados
        Persistência  RegistroDeAuditoriaJpaRepository.save
```

**B — síncrona, remota:** a chamada HTTP ao serviço aparece na faixa **Integração** e domina o tempo da requisição.

```
    Aplicação     AuditoriaSincrona.registrar           24,14 ms
      Integração    TrilhaRemota.entregar               23,34 ms
```

**C — assíncrona, remota:** dentro da requisição, só um `INSERT` pequeno na caixa de saída. A entrega ao serviço não aparece no rastro, porque acontece em outra thread, depois da resposta.

```
    Aplicação     AuditoriaAssincrona.registrar          2,15 ms
      Persistência  CaixaDeSaidaJpa.guardar              1,33 ms
        Persistência  EventoPendenteJpaRepository.save   1,30 ms
```

## Leitura dos números

- **Extrair o serviço sem a entrega assíncrona seria um retrocesso.** O modo B dobra o tempo da leitura do prontuário: de 20 para 40 ms na mediana, de 27 para 55 ms no p95. Pior: a disponibilidade da clínica passa a depender do serviço (veja a queda abaixo).
- **Com a caixa de saída, a extração sai de graça no caminho da requisição.** O custo da auditoria caiu de 4,6 para 2,8 ms em relação ao "antes", porque gravar uma linha pequena na caixa de saída é mais barato que a gravação síncrona da trilha.
- C e D têm o mesmo custo de auditoria. Isso confirma que, com a entrega assíncrona, **onde a trilha mora deixa de importar para o usuário**.
- **Limites da medição:** uma máquina, *loopback* e H2 em memória. Em rede real, o modo B pioraria (latência de rede) e C ficaria igual. As diferenças no tempo total entre A, C e D (±3 ms) estão dentro do ruído de uma JVM local; a diferença de B não está.

## Defasagem da trilha (o custo da assincronia)

Com o modo C, foram feitas 50 leituras do prontuário do paciente 5. Depois, comparamos no serviço o `quando` (hora da operação, carimbada no monólito) com o `recebidoEm` (hora da chegada no serviço).

| Situação | Defasagem mediana | Defasagem máxima |
|---|---:|---:|
| Serviço no ar | **28 ms** | 45 ms |
| Serviço derrubado por cerca de 19 s e religado | — | **18,8 s** |

O RNF02 aceita até 1 minuto entre o acesso e o registro (E1). Em operação normal, a folga é de mais de 1.000 vezes.

## Queda do serviço (PF-1: "o que acontece quando o serviço está fora do ar")

Experimento com os dois processos rodando. O processo do serviço de auditoria foi encerrado no meio do uso.

| Passo | Modo C (assíncrono, o padrão) | Modo B (síncrono) |
|---|---|---|
| Profissional lê 20 prontuários com o serviço fora | **20 × 200 OK** (mediana de 21 ms no cliente) | — |
| Login com o serviço fora | 200 OK | **503 "Serviço indisponível" em 0,2 s: ninguém entra** |
| `GET /api/auditoria/situacao` | `pendentes: 22`, `ultimaFalha: "O serviço de auditoria não respondeu (ResourceAccessException)..."` | — |
| Administração consulta a trilha | **503 em 60 ms** (falha rápida, Problem Details) | 503 |
| Serviço religado | Caixa de saída **esvaziada em cerca de 1 s** (varredura e espera exponencial); 20 registros do paciente 6 presentes com a hora original | — |
| `GET :8081/api/registros/integridade` | `{"integra": true, "registrosConferidos": 23}` | — |

> O serviço religado usa H2 em memória, então a trilha anterior à queda não sobrevive ao reinício do *serviço*. Os eventos que esperavam na caixa de saída do *monólito* chegaram todos. Com o perfil `postgres` (`docker compose`), a trilha também persiste.

## Como repetir

```sh
mvn install                                                         # raiz: compila e testa tudo
java -jar servico-auditoria/target/servico-auditoria-1.0.0.jar      # terminal 1
java -jar monolito/target/saudecerta-1.0.0.jar \
     --saudecerta.auditoria.destino=remoto \
     --saudecerta.auditoria.entrega=assincrona                      # terminal 2 (troque para "sincrona" no modo B)
```

Abra a barra do Raio-X na interface, entre como `ana` e abra um prontuário. Para a queda, encerre o terminal 1 e continue usando a clínica. Entre como `admin` e abra "Auditoria" para ver os pendentes. Religue o serviço e clique em "Entregar pendentes agora".
