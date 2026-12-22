# Matriz de rastreabilidade

Requisito → decisão → componente/tática → como se verifica. Ao concluir uma missão, acrescente as linhas correspondentes.

## Requisitos funcionais

| ID | Requisito | Componentes | Verificação |
|---|---|---|---|
| RF01 | Entrar com usuário e senha | `AuthController`, `AutenticacaoService` | `FluxoDaClinicaTest.recusaSenhaErrada` |
| RF02 | Acesso conforme o perfil | `SecurityConfig` | `FluxoDaClinicaTest.prontuarioRestritoAProfissionais` |
| RF03 | Manter pacientes (CPF válido e único) | `PacienteController`, `PacienteService`, `Cpf` | `CpfTest`; roteiro, etapa 2 |
| RF04 | Manter profissionais e especialidades | `ProfissionalController`, `ProfissionalService` | roteiro, etapa 6 |
| RF05 | Ver a agenda do dia por profissional | `AgendaController`, `AgendaService` | roteiro, etapa 3 |
| RF06 | Agendar consulta sem conflito de horário | `Consulta.agendar`, `Consulta.conflitaCom`, `AgendaService.agendar` | `ConsultaTest`; `AgendaServiceTest`; cenários concorrentes em `FluxoDaClinicaTest` (ADR 0011) |
| RF07 | Confirmar a chegada do paciente | `Consulta.confirmarChegada` | `ConsultaTest.cicloDeVida` |
| RF08 | Cancelar consulta com motivo | `Consulta.cancelar` | `ConsultaTest.regrasDeCancelamento` |
| RF09 | Resumo do dia | `PainelService` | roteiro, etapa 1 |
| RF10 | Iniciar atendimento (só o profissional da consulta, após a chegada) | `ProntuarioService.iniciar`, `Consulta.iniciarAtendimento` | `ConsultaTest.atendimentoExigeChegada` |
| RF11 | Registrar queixa, evolução e conduta | `Atendimento.registrar` | `AtendimentoTest` |
| RF12 | Finalizar atendimento, que passa a ser imutável | `Atendimento.finalizar` | `AtendimentoTest.finalizadoEhImutavel` |
| RF13 | Consultar o histórico clínico do paciente | `ProntuarioService.doPaciente` | `FluxoDaClinicaTest.prontuarioRestritoAProfissionais` |
| RF14 | Consultar a trilha de auditoria | `AuditoriaController`, `ConsultaDaAuditoria`, `TrilhaDeAuditoria` (local ou `TrilhaRemota` → serviço de auditoria) | `FluxoDaClinicaTest.leituraDeProntuarioEhAuditada`; `ServicoDeAuditoriaTest.recebeEConsulta` |
| RF15 | Remarcar consulta | `AgendaService.remarcar`, `Consulta.remarcar` | `ConsultaTest`, `FluxoDaClinicaTest.remarcacaoExibeVagasSemConflitosERegistraOsDoisHorarios` |
| RF16 | Prescrever medicamentos | `ProntuarioService.prescrever`, `Prescricao` | `PrescricaoTest`, `FluxoDaClinicaTest.prescricoesValidamResponsavelEAlergiaEConstamNoHistoricoEAuditoria` |
| RF17 | Relatórios de consultas | `PainelService.relatorioDeConsultas` | `PeriodoDoRelatorioTest`, `FluxoDaClinicaTest.relatorioContaConsultasNoPeriodoInclusivo` |
| RF18 | Portal do paciente | `PortalController`, `AgendaService.minhasConsultas` | `FluxoDaClinicaTest.portalUsaPacienteDoTokenESoCancelaConsultaFuturaPropria` |

## Requisitos não funcionais

| ID | Requisito | Decisão | Componente / tática | Verificação |
|---|---|---|---|---|
| RNF01 | Dados de saúde só para quem precisa (LGPD) | ADR 0004 | RBAC por rota; administrador não lê prontuário | `prontuarioRestritoAProfissionais` |
| RNF02 | Todo acesso ao prontuário é auditável | ADR 0012 (substitui 0003) | `Auditoria.registrar` em leitura e escrita → caixa de saída na mesma transação → despacho com nova tentativa; destino idempotente pelo `eventoId` | `leituraDeProntuarioEhAuditada`; `DespachanteDaAuditoriaTest` (queda sem perda, reentrega sem duplicar); `AuditoriaAssincronaTest` |
| RNF03 | Senhas nunca em claro | ADR 0005 | hash BCrypt; token assinado | revisão de `Usuario` e `SecurityConfig` |
| RNF04 | Novos módulos sem impacto no núcleo | ADRs 0001, 0013 | módulos com pacote `api`; sem ciclos; a extração da auditoria não alterou nenhum módulo cliente | `ArquiteturaTest` (regras de módulo + `quem_audita_nao_sabe_onde_a_trilha_mora`) |
| RNF05 | Regras de negócio testáveis sem infraestrutura | ADR 0002 | domínio puro; portas e adaptadores | `ArquiteturaTest.dominio_nao_conhece_framework...`; testes de domínio e dos casos de uso em memória (`AgendaServiceTest`, `ProntuarioServiceTest`) |
| RNF06 | Busca de paciente e abertura de prontuário em menos de 2 s | ADR 0012 | consultas simples; junção de nomes em lote; auditoria fora do caminho crítico | Raio-X: abertura do prontuário com mediana de 17,5 ms e p95 de 27,9 ms ([`medicoes-raio-x.md`](medicoes-raio-x.md)). **Lacuna:** não há teste automatizado de desempenho |
| RNF07 | Agenda disponível no horário da clínica | ADRs 0012, 0013 | a queda do serviço de auditoria não interrompe a clínica (caixa de saída); timeouts curtos. **Lacuna:** o monólito continua sendo processo único | `AuditoriaAssincronaTest.ServicoForaDoAr`; experimento de queda em `medicoes-raio-x.md` |
| RNF08 | Recepção opera com poucos cliques | — | agendar a partir da própria grade | roteiro, etapa 3 |

## Requisitos novos do Projeto Final

| ID | Requisito | Decisão | Componente / tática | Verificação |
|---|---|---|---|---|
| RNF09 | A queda do serviço de auditoria não interrompe a operação clínica nem perde eventos | ADRs 0012, 0013 | caixa de saída transacional; nova tentativa com espera exponencial (2 s → 5 min); leitura da trilha com falha rápida (503) | `DespachanteDaAuditoriaTest.servicoForaDoArNaoPerdeEventoEReagendaComEsperaCrescente`; `AuditoriaAssincronaTest`; `TrilhaRemotaTest` |
| RNF10 | Alterações na trilha de auditoria são detectáveis | ADR 0013 | hash SHA-256 encadeado; banco e credenciais próprios do serviço | `ServicoDeAuditoriaTest.detectaAdulteracao`; `EncadeamentoTest` |
| RNF11 | Só clientes autorizados gravam ou leem a trilha no serviço | ADR 0013 | `X-Api-Key` comparada em tempo constante; usuários finais só falam com o monólito | `ServicoDeAuditoriaTest.exigeChave`; `TrilhaRemotaTest.enviaOLoteComAChaveEConsultaPorPaciente` |
| RNF12 | A trilha registra a hora real da operação, mesmo entregue depois | ADR 0012 | `EventoPendente` carimba `ocorridoEm` ao enfileirar; o serviço guarda `quando` e `recebidoEm` | `EventoPendenteTest`; `DespachanteDaAuditoriaTest` (hora original preservada após a queda) |
| RNF13 | A observação das camadas é reutilizável por outras aplicações | ADR 0014 | `raiox-spring-boot-starter` 1.0.0 com autoconfiguração; usado pelo monólito e pelo serviço | `RaioXAutoConfigurationTest`; `ServicoDeAuditoriaTest.recebeEConsulta` (cabeçalho `X-Raio-X`) |

As lacunas estão registradas de propósito: uma matriz honesta mostra também o que ainda não é atendido.
