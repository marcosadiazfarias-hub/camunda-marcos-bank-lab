import { CommonModule, CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subscription, interval, switchMap, takeWhile } from 'rxjs';
import {
  PropostaHistoricoItem,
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
  protected readonly feedback = signal<{ sucesso: boolean; texto: string } | null>(null);
  protected readonly statusAtual = signal<PropostaStatusResponse | null>(null);
  protected readonly tarefasPendentes = signal<TarefaManualResponse[]>([]);
  protected readonly historico = signal<PropostaHistoricoItem[]>([]);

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
          sucesso: resultado.sucesso,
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
      });
  }

  atualizarTarefas(): void {
    this.propostaService.listarTarefas().subscribe((tasks) => this.tarefasPendentes.set(tasks));
  }

  aprovarTarefa(userTaskKey: number, propostaId?: string): void {
    this.aprovandoTaskKey.set(userTaskKey);
    this.propostaService.aprovarTarefa(userTaskKey).subscribe((ok) => {
      this.aprovandoTaskKey.set(null);
      if (ok) {
        this.atualizarTarefas();
        if (propostaId) {
          this.iniciarAcompanhamento(propostaId);
        }
      }
    });
  }

  private iniciarAcompanhamento(propostaId: string): void {
    this.pollingSub?.unsubscribe();
    this.pollingSub = interval(1500)
      .pipe(
        switchMap(() => this.propostaService.consultarStatus(propostaId)),
        takeWhile((status, index) => {
          if (status) {
            this.statusAtual.set(status);
            if (status.userTaskKey) {
              this.atualizarTarefas();
            }
            if (status.state === 'COMPLETED' || status.state === 'TERMINATED') {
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
