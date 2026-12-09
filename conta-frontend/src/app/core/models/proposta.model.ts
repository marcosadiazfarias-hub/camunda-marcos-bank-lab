export interface PropostaConta {
  propostaId: string;
  cpf: string;
  nomeCliente: string;
  rendaMensal: number;
}

export type FluxoPrevisto = 'APROVACAO_AUTOMATICA' | 'MESA_MANUAL' | 'FRAUDE_DETECTADA';

export interface PropostaStatusResponse {
  propostaId: string;
  processInstanceKey: number | null;
  state: string;
  numeroConta: string | null;
  statusFinal: string | null;
  antifraudeOk: boolean | null;
  userTaskKey: number | null;
}

export interface TarefaManualResponse {
  userTaskKey: number;
  processInstanceKey: number;
  propostaId: string;
  nomeCliente: string;
  cpf: string;
  rendaMensal: string;
}

export interface PropostaHistoricoItem {
  propostaId: string;
  nomeCliente: string;
  cpfMascarado: string;
  rendaMensal: number;
  fluxoPrevisto: FluxoPrevisto;
  statusHttp: number;
  mensagem: string;
  sucesso: boolean;
  enviadaEm: Date;
}

export interface PropostaHistoricoPersistido {
  propostaId: string;
  cpfMascarado: string;
  nomeCliente: string;
  rendaMensal: number;
  status: string;
  numeroConta: string | null;
  criadoEm: string;
  atualizadoEm: string;
}

export interface AuditoriaEvento {
  id: number;
  propostaId: string;
  evento: string;
  detalhe: string;
  correlationId: string | null;
  ocorridoEm: string;
}
