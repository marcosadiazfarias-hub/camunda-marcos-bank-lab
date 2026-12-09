import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { FluxoPrevisto } from '../../core/models/proposta.model';

interface BpmnStage {
  id: string;
  codigo: string;
  titulo: string;
  detalhe: string;
  ativo: boolean;
  alerta?: boolean;
}

@Component({
  selector: 'app-bpmn-flow-3d',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './bpmn-flow-3d.component.html',
  styleUrl: './bpmn-flow-3d.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class BpmnFlow3dComponent {
  readonly fluxoPrevisto = input<FluxoPrevisto>('APROVACAO_AUTOMATICA');

  protected readonly stages = computed<BpmnStage[]>(() => {
    const fluxo = this.fluxoPrevisto();
    const isFraude = fluxo === 'FRAUDE_DETECTADA';
    const isManual = fluxo === 'MESA_MANUAL';

    return [
      {
        id: 'start',
        codigo: 'msg_proposta_recebida',
        titulo: '1. Recebimento Idempotente',
        detalhe: 'Correlacao via propostaId e TTL de 24h no Camunda 8.8.',
        ativo: true
      },
      {
        id: 'fraude',
        codigo: 'validar-fraude',
        titulo: '2. Motor Antifraude',
        detalhe: isFraude
          ? 'CPF iniciado em 000 dispara erro BPMN FRAUDE_DETECTADA.'
          : 'Politica antifraude aprovada (antifraudeOk = true).',
        ativo: true,
        alerta: isFraude
      },
      {
        id: 'gateway',
        codigo: 'Gateway Renda >= 5000',
        titulo: isManual ? '3. Mesa de Analise Humana' : '3. Aprovacao Automatica FEEL',
        detalhe: isFraude
          ? 'Fluxo desviado para EndEvent Conta Rejeitada.'
          : isManual
            ? 'Renda inferior a R$ 5.000: mesa decide aprovar ou negar abertura.'
            : 'Renda >= R$ 5.000 segue direto para efetivacao.',
        ativo: !isFraude
      },
      {
        id: 'efetivar',
        codigo: 'efetivar-conta',
        titulo: '4. Efetivacao da Conta',
        detalhe: isFraude
          ? 'Etapa nao executada por bloqueio antifraude.'
          : 'Gera conta 341-XXXXXXXX e conclui o processo.',
        ativo: fluxo === 'APROVACAO_AUTOMATICA'
      }
    ];
  });
}
