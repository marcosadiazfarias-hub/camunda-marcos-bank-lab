import { CommonModule, CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subscription, interval, switchMap, takeWhile } from 'rxjs';
import {
  AuditoriaEvento,
  PropostaHistoricoItem,
  PropostaHistoricoPersistido,
  PropostaStatusResponse,
  TarefaManualResponse
} from './core/models/proposta.model';
import { PropostaService } from './core/services/proposta.service';
import {
  cpfElevenDigitsValidator,
  formatCpf,
  maskCpfDisplay,
  sanitizeDigits
} from './core/validators/cpf.validator';
import { BpmnFlow3dComponent } from './features/bpmn-flow-3d/bpmn-flow-3d.component';
import { Card3dComponent } from './features/card-3d/card-3d.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    CurrencyPipe,
    DatePipe,
    Card3dComponent,
    BpmnFlow3dComponent
  ],
  templateUrl: './app.html',
  styleUrl: './app.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class App implements OnInit, OnDestroy {
  private readonly fb = inject(FormBuilder);
  private readonly propostaService = inject(PropostaService);
  private pollingSub?: Subscription;

  protected readonly enviando = signal(false);
  protected readonly aprovandoTaskKey = signal<number | null>(null);
  protected readonly feedback = signal<{ tipo: 'success' | 'decision' | 'error'; titulo: string; texto: string } | null>(null);
  protected readonly statusAtual = signal<PropostaStatusResponse | null>(null);
  protected readonly tarefasPendentes = signal<TarefaManualResponse[]>([]);
  protected readonly historico = signal<PropostaHistoricoItem[]>([]);
  protected readonly historicoBanco = signal<PropostaHistoricoPersistido[]>([]);
  protected readonly auditoriaEventos = signal<AuditoriaEvento[]>([]);
  protected readonly abaBanco = signal<'historico' | 'auditoria'>('historico');
  protected readonly filtroAuditoria = signal('');
  protected readonly modalAuditoriaAberto = signal(false);
  protected readonly sortHistCol = signal<keyof PropostaHistoricoPersistido>('atualizadoEm');
  protected readonly sortHistDir = signal<'asc' | 'desc'>('desc');
  protected readonly sortAuditCol = signal<keyof AuditoriaEvento>('id');
  protected readonly sortAuditDir = signal<'asc' | 'desc'>('desc');
  private readonly tarefasConcluidas = new Set<number>();

  protected readonly historicoOrdenado = computed(() => {
    const col = this.sortHistCol();
    const dir = this.sortHistDir() === 'asc' ? 1 : -1;
    return [...this.historicoBanco()].sort((a, b) => this.compararValores(a[col], b[col]) * dir);
  });

  protected readonly auditoriaOrdenada = computed(() => {
    const col = this.sortAuditCol();
    const dir = this.sortAuditDir() === 'asc' ? 1 : -1;
    return [...this.auditoriaEventos()].sort((a, b) => this.compararValores(a[col], b[col]) * dir);
  });

  protected readonly form = this.fb.nonNullable.group({
    propostaId: [this.gerarPropostaId(), [Validators.required, Validators.minLength(3)]],
    nomeCliente: ['Ana Carolina Silva', [Validators.required, Validators.minLength(3)]],
    cpf: ['123.456.789-01', [Validators.required, cpfElevenDigitsValidator()]],
    rendaMensal: [8500, [Validators.required, Validators.min(1)]]
  });

  protected readonly nomeAtual = signal(this.form.controls.nomeCliente.value);
  protected readonly cpfAtual = signal(this.form.controls.cpf.value);
  protected readonly rendaAtual = signal(this.form.controls.rendaMensal.value);
  protected readonly propostaIdAtual = signal(this.form.controls.propostaId.value);

  protected readonly fluxoPrevisto = computed(() =>
    this.propostaService.preverFluxoBpmn(this.cpfAtual(), Number(this.rendaAtual()) || 0)
  );

  constructor() {
    this.form.valueChanges.subscribe((value) => {
      this.nomeAtual.set(value.nomeCliente ?? '');
      this.cpfAtual.set(value.cpf ?? '');
      this.rendaAtual.set(Number(value.rendaMensal) || 0);
      this.propostaIdAtual.set(value.propostaId ?? '');
    });
  }

  ngOnInit(): void {
    this.atualizarTarefas();
    this.atualizarBanco();
  }

  ngOnDestroy(): void {
    this.pollingSub?.unsubscribe();
  }

  onCpfInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    const formatted = formatCpf(input.value);
    this.form.controls.cpf.setValue(formatted, { emitEvent: true });
    input.value = formatted;
  }

  gerarNovoId(): void {
    this.form.controls.propostaId.setValue(this.gerarPropostaId());
    this.feedback.set(null);
  }

  aplicarCenario(cenario: 'aprovacao' | 'mesa' | 'fraude'): void {
    this.feedback.set(null);
    if (cenario === 'aprovacao') {
      this.form.patchValue({
        propostaId: this.gerarPropostaId(),
        nomeCliente: 'Ana Carolina Silva',
        cpf: '123.456.789-01',
        rendaMensal: 8500
      });
      return;
    }

    if (cenario === 'mesa') {
      this.form.patchValue({
        propostaId: this.gerarPropostaId(),
        nomeCliente: 'Carlos Eduardo Souza',
        cpf: '987.654.321-00',
        rendaMensal: 3200
      });
      return;
    }

    this.form.patchValue({
      propostaId: this.gerarPropostaId(),
      nomeCliente: 'Registro Bloqueado Teste',
      cpf: '000.111.222-33',
      rendaMensal: 12000
    });
  }

  enviar(): void {
    if (this.form.invalid || this.enviando()) {
      this.form.markAllAsTouched();
      return;
    }

    const raw = this.form.getRawValue();
    const fluxo = this.propostaService.preverFluxoBpmn(raw.cpf, raw.rendaMensal);

    this.enviando.set(true);
    this.feedback.set(null);
    this.statusAtual.set(null);

    this.propostaService
      .enviarProposta({
        propostaId: raw.propostaId,
        cpf: sanitizeDigits(raw.cpf),
        nomeCliente: raw.nomeCliente,
        rendaMensal: Number(raw.rendaMensal)
      })
      .subscribe((resultado) => {
        this.enviando.set(false);
        this.feedback.set({
          tipo: resultado.sucesso ? 'success' : 'error',
          titulo: resultado.sucesso ? 'Requisicao Aceita' : 'Falha no Envio',
          texto: resultado.mensagem
        });

        this.historico.update((itens) => [
          {
            propostaId: raw.propostaId,
            nomeCliente: raw.nomeCliente,
            cpfMascarado: maskCpfDisplay(raw.cpf),
            rendaMensal: Number(raw.rendaMensal),
            fluxoPrevisto: fluxo,
            statusHttp: resultado.statusHttp,
            mensagem: resultado.mensagem,
            sucesso: resultado.sucesso,
            enviadaEm: new Date()
          },
          ...itens
        ]);

        if (resultado.sucesso) {
          this.iniciarAcompanhamento(raw.propostaId);
        }
        this.atualizarBanco();
      });
  }

  atualizarTarefas(): void {
    this.propostaService
      .listarTarefas()
      .subscribe((tasks) =>
        this.tarefasPendentes.set(tasks.filter((t) => !this.tarefasConcluidas.has(t.userTaskKey)))
      );
  }

  atualizarBanco(): void {
    this.propostaService
      .listarHistoricoPersistido()
      .subscribe((items) => this.historicoBanco.set(items));
    this.propostaService
      .listarAuditoria(this.filtroAuditoria())
      .subscribe((events) => this.auditoriaEventos.set(events));
  }

  selecionarAbaBanco(aba: 'historico' | 'auditoria'): void {
    this.abaBanco.set(aba);
    this.atualizarBanco();
  }

  verAuditoriaProposta(propostaId: string): void {
    this.filtroAuditoria.set(propostaId);
    this.abaBanco.set('auditoria');
    this.atualizarBanco();
  }

  limparFiltroAuditoria(): void {
    this.filtroAuditoria.set('');
    this.atualizarBanco();
  }

  abrirConferenciaBanco(): void {
    this.atualizarBanco();
    this.modalAuditoriaAberto.set(true);
  }

  fecharModalAuditoria(): void {
    this.modalAuditoriaAberto.set(false);
  }

  imprimirAuditoria(): void {
    window.print();
  }

  ordenarHistorico(col: keyof PropostaHistoricoPersistido): void {
    if (this.sortHistCol() === col) {
      this.sortHistDir.update((d) => (d === 'asc' ? 'desc' : 'asc'));
    } else {
      this.sortHistCol.set(col);
      this.sortHistDir.set('asc');
    }
  }

  ordenarAuditoria(col: keyof AuditoriaEvento): void {
    if (this.sortAuditCol() === col) {
      this.sortAuditDir.update((d) => (d === 'asc' ? 'desc' : 'asc'));
    } else {
      this.sortAuditCol.set(col);
      this.sortAuditDir.set('asc');
    }
  }

  private compararValores(a: unknown, b: unknown): number {
    if (a == null && b == null) return 0;
    if (a == null) return -1;
    if (b == null) return 1;
    if (typeof a === 'number' && typeof b === 'number') {
      return a - b;
    }
    return String(a).localeCompare(String(b), 'pt-BR', { numeric: true, sensitivity: 'base' });
  }

  aprovarTarefa(userTaskKey: number, propostaId?: string): void {
    this.concluirTarefa(userTaskKey, true, propostaId);
  }

  negarTarefa(userTaskKey: number, propostaId?: string): void {
    this.concluirTarefa(userTaskKey, false, propostaId);
  }

  private concluirTarefa(userTaskKey: number, aprovar: boolean, propostaId?: string): void {
    this.aprovandoTaskKey.set(userTaskKey);
    const request$ = aprovar
      ? this.propostaService.aprovarTarefa(userTaskKey, propostaId)
      : this.propostaService.negarTarefa(userTaskKey, propostaId);

    request$.subscribe((ok) => {
      this.aprovandoTaskKey.set(null);
      if (!ok) {
        this.feedback.set({
          tipo: 'error',
          titulo: 'Falha no Envio',
          texto: `Nao foi possivel ${aprovar ? 'aprovar' : 'negar'} a tarefa #${userTaskKey}.`
        });
        return;
      }

      this.tarefasConcluidas.add(userTaskKey);
      this.tarefasPendentes.update((tasks) =>
        tasks.filter((t) => t.userTaskKey !== userTaskKey)
      );
      this.feedback.set({
        tipo: aprovar ? 'success' : 'decision',
        titulo: aprovar ? 'Requisicao Aceita' : 'Decisao Registrada',
        texto: aprovar
          ? `Aprovacao manual registrada para ${propostaId ?? 'tarefa #' + userTaskKey}. Efetivando conta...`
          : `Abertura de conta negada pela mesa para ${propostaId ?? 'tarefa #' + userTaskKey}.`
      });

      this.statusAtual.update((current) => ({
        propostaId: propostaId ?? current?.propostaId ?? '',
        processInstanceKey: current?.processInstanceKey ?? null,
        state: aprovar ? 'ACTIVE' : 'COMPLETED',
        numeroConta: aprovar ? (current?.numeroConta ?? null) : null,
        statusFinal: aprovar ? (current?.statusFinal ?? null) : 'CONTA_NEGADA',
        antifraudeOk: current?.antifraudeOk ?? true,
        userTaskKey: null
      }));

      if (propostaId) {
        this.iniciarAcompanhamento(propostaId, aprovar ? undefined : 'CONTA_NEGADA');
      }
      this.atualizarBanco();
    });
  }

  private iniciarAcompanhamento(propostaId: string, esperadoStatusFinal?: string): void {
    this.pollingSub?.unsubscribe();
    this.pollingSub = interval(1500)
      .pipe(
        switchMap(() => this.propostaService.consultarStatus(propostaId)),
        takeWhile((status, index) => {
          if (status) {
            const tarefaJaConcluida =
              status.userTaskKey !== null && this.tarefasConcluidas.has(status.userTaskKey);

            this.statusAtual.set(
              tarefaJaConcluida
                ? {
                    ...status,
                    userTaskKey: null,
                    state: esperadoStatusFinal ? 'COMPLETED' : status.state,
                    statusFinal: esperadoStatusFinal ?? status.statusFinal
                  }
                : status
            );

            if (status.userTaskKey && !tarefaJaConcluida) {
              this.atualizarTarefas();
            }
            this.atualizarBanco();
            if (status.state === 'COMPLETED' || status.state === 'TERMINATED') {
              this.atualizarTarefas();
              return false;
            }
          }
          return index < 15;
        }, true)
      )
      .subscribe();
  }

  private gerarPropostaId(): string {
    const suffix = Math.random().toString(36).substring(2, 8).toUpperCase();
    return `PROP-${suffix}`;
  }
}
