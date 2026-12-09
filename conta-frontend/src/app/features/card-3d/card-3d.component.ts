import { CommonModule, CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { FluxoPrevisto } from '../../core/models/proposta.model';
import { maskCpfDisplay } from '../../core/validators/cpf.validator';

@Component({
  selector: 'app-card-3d',
  standalone: true,
  imports: [CommonModule, CurrencyPipe],
  templateUrl: './card-3d.component.html',
  styleUrl: './card-3d.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class Card3dComponent {
  readonly nomeCliente = input<string>('');
  readonly cpf = input<string>('');
  readonly rendaMensal = input<number>(0);
  readonly propostaId = input<string>('');
  readonly fluxoPrevisto = input<FluxoPrevisto>('APROVACAO_AUTOMATICA');

  protected readonly rotateX = signal(0);
  protected readonly rotateY = signal(0);
  protected readonly glareX = signal(50);
  protected readonly glareY = signal(50);
  protected readonly isHovering = signal(false);

  protected readonly nomeExibido = computed(() => {
    const nome = this.nomeCliente().trim();
    return nome ? nome.toUpperCase() : 'TITULAR DA CONTA';
  });

  protected readonly cpfMascarado = computed(() => maskCpfDisplay(this.cpf()));

  protected readonly segmento = computed(() => {
    if (this.fluxoPrevisto() === 'FRAUDE_DETECTADA') {
      return 'Bloqueio Preventivo';
    }
    return this.rendaMensal() >= 5000 ? 'Banco Marcos Personnalite' : 'Banco Marcos Uniclass';
  });

  protected readonly statusLabel = computed(() => {
    switch (this.fluxoPrevisto()) {
      case 'FRAUDE_DETECTADA':
        return 'Risco Antifraude';
      case 'MESA_MANUAL':
        return 'Analise Mesa';
      default:
        return 'Aprovacao Direta';
    }
  });

  protected readonly cardTransform = computed(
    () =>
      `perspective(1100px) rotateX(${this.rotateX()}deg) rotateY(${this.rotateY()}deg) scale3d(${
        this.isHovering() ? 1.02 : 1
      }, ${this.isHovering() ? 1.02 : 1}, 1)`
  );

  onPointerMove(event: PointerEvent): void {
    const target = event.currentTarget as HTMLElement;
    const rect = target.getBoundingClientRect();
    const x = (event.clientX - rect.left) / rect.width;
    const y = (event.clientY - rect.top) / rect.height;

    this.isHovering.set(true);
    this.rotateY.set(Number(((x - 0.5) * 18).toFixed(2)));
    this.rotateX.set(Number(((0.5 - y) * 16).toFixed(2)));
    this.glareX.set(Math.round(x * 100));
    this.glareY.set(Math.round(y * 100));
  }

  onPointerLeave(): void {
    this.isHovering.set(false);
    this.rotateX.set(0);
    this.rotateY.set(0);
    this.glareX.set(50);
    this.glareY.set(50);
  }
}
