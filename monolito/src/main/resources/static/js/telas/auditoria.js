import { api } from '../api.js';
import { html, desenhar, dataEHora } from '../util.js';

const ACOES = {
  LOGIN: 'Entrou no sistema',
  LOGIN_RECUSADO: 'Tentativa de acesso recusada',
  PACIENTE_CADASTRADO: 'Cadastrou paciente',
  PACIENTE_ALTERADO: 'Alterou cadastro de paciente',
  PACIENTE_INATIVADO: 'Inativou paciente',
  CONSULTA_AGENDADA: 'Agendou consulta',
  CHEGADA_CONFIRMADA: 'Confirmou chegada',
  CONSULTA_CANCELADA: 'Cancelou consulta',
  ATENDIMENTO_INICIADO: 'Iniciou atendimento',
  ATENDIMENTO_FINALIZADO: 'Finalizou atendimento',
  PRONTUARIO_LIDO: 'Leu prontuário',
  PRONTUARIO_ALTERADO: 'Alterou prontuário',
  CONSULTA_REMARCADA: 'Remarcou consulta',
  PRESCRICAO_EMITIDA: 'Emitiu prescrição',
  PRESCRICOES_LIDAS: 'Leu prescrições',
};

let pacienteId = '';

// Situação da entrega assíncrona (ADR 0012): o que ainda está na caixa de saída do monólito.
function painelDaEntrega(situacao) {
  if (!situacao) return '';
  return html`
    <div class="indicadores entrega-auditoria">
      <div class="indicador"><b>${situacao.entrega === 'assincrona' ? 'Assíncrona' : 'Síncrona'}</b><span>entrega</span></div>
      <div class="indicador"><b class="${situacao.pendentes > 0 ? 'atrasado' : ''}">${situacao.pendentes}</b><span>aguardando entrega</span></div>
      <div class="indicador"><b>${situacao.entreguesDesdeInicio}</b><span>entregues desde o início</span></div>
      <div class="indicador largo"><span>destino</span>${situacao.destino}
        ${situacao.ultimaFalha ? html`<br><small>Última falha: ${dataEHora(situacao.ultimaFalhaEm)}</small>` : ''}</div>
    </div>`;
}

export async function telaAuditoria(area) {
  // A situação vem do próprio monólito; a trilha pode estar em outro serviço (ADR 0013).
  const [situacao, pacientes, trilha] = await Promise.all([
    api.situacaoDaAuditoria().catch(() => null),
    api.pacientes('').catch(() => []),
    api.auditoria(pacienteId).then((registros) => ({ registros }), (erro) => ({ erro })),
  ]);
  const nomes = new Map(pacientes.map((p) => [p.id, p.nome]));
  const registros = trilha.registros ?? [];

  desenhar(area, html`
    <header class="cabecalho">
      <div>
        <h1>Trilha de auditoria</h1>
        <p class="subtitulo">Quem fez o quê, e quando. A administração vê a trilha, mas não o conteúdo dos prontuários.</p>
      </div>
      <button type="button" class="botao" id="despachar">Entregar pendentes agora</button>
    </header>
    ${painelDaEntrega(situacao)}
    <label class="busca">Mostrar apenas o que envolve o paciente
      <select id="filtro-paciente">
        <option value="">Todos os registros</option>
        ${pacientes.map((p) => html`<option value="${p.id}" ${String(p.id) === pacienteId ? 'selected' : ''}>${p.nome}</option>`)}
      </select>
    </label>
    ${trilha.erro ? html`<p class="vazio aviso-erro">${trilha.erro.detalhe}
        Os novos eventos continuam guardados na caixa de saída e serão entregues quando o serviço voltar.</p>`
    : registros.length === 0 ? html`<p class="vazio">Nenhum registro para este filtro.</p>` : html`
      <table class="tabela">
        <thead><tr><th>Quando</th><th>Usuário</th><th>Ação</th><th>Paciente</th><th>Detalhe</th></tr></thead>
        <tbody>
          ${registros.map((r) => html`
            <tr class="${r.acao.startsWith('PRONTUARIO') ? 'sensivel' : ''} ${r.acao === 'LOGIN_RECUSADO' ? 'recusado' : ''}">
              <td class="numero">${dataEHora(r.quando)}</td>
              <td>${r.usuario ?? ''} <small>${r.perfil ?? ''}</small></td>
              <td>${ACOES[r.acao] ?? r.acao}</td>
              <td>${r.pacienteId ? (nomes.get(r.pacienteId) ?? `#${r.pacienteId}`) : ''}</td>
              <td>${r.detalhe ?? ''}</td>
            </tr>`)}
        </tbody>
      </table>
      <p class="dica">São exibidos os 200 registros mais recentes.</p>`}`);

  area.querySelector('#despachar').addEventListener('click', async () => {
    await api.despacharAuditoria().catch(() => null);
    telaAuditoria(area);
  });
  area.querySelector('#filtro-paciente').addEventListener('change', (evento) => {
    pacienteId = evento.target.value;
    telaAuditoria(area);
  });
}
