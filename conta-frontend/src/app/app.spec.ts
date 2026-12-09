import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { App } from './app';

describe('App', () => {
  let httpMock: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideHttpClient(), provideHttpClientTesting()]
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  function flushInitialLoads(tasks: unknown[] = []): void {
    httpMock.expectOne('/propostas/tarefas').flush(tasks);
    httpMock.expectOne('/propostas/historico').flush([]);
    httpMock.expectOne('/propostas/auditoria').flush([]);
  }

  it('should create the application', () => {
    const fixture = TestBed.createComponent(App);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('should render Banco Marcos Conta Orchestrator header', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    flushInitialLoads();
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('.brand-title')?.textContent).toContain('Banco Marcos Conta Orchestrator');
    const auditBtn = compiled.querySelector('.topbar-db-btn') as HTMLButtonElement;
    expect(auditBtn?.textContent?.trim()).toBe('Auditoria');
    expect(compiled.querySelector('.modal-backdrop')).toBeNull();
    expect(compiled.querySelector('h1')?.textContent).toContain('Simulador de Abertura de Conta Bancaria');

    auditBtn.click();
    httpMock.expectOne('/propostas/historico').flush([
      {
        propostaId: 'PROP-B',
        cpfMascarado: '123.***.***-01',
        nomeCliente: 'Bruno',
        rendaMensal: 5000,
        status: 'CONTA_ABERTA',
        numeroConta: '341-BBBB',
        criadoEm: '2026-12-09T10:00:00Z',
        atualizadoEm: '2026-12-09T10:02:00Z'
      },
      {
        propostaId: 'PROP-A',
        cpfMascarado: '123.***.***-02',
        nomeCliente: 'Ana',
        rendaMensal: 8000,
        status: 'CONTA_ABERTA',
        numeroConta: '341-AAAA',
        criadoEm: '2026-12-09T10:00:00Z',
        atualizadoEm: '2026-12-09T10:01:00Z'
      }
    ]);
    httpMock.expectOne('/propostas/auditoria').flush([]);
    fixture.detectChanges();
    expect(compiled.querySelector('.modal-backdrop')).not.toBeNull();

    const sortPropostaBtn = compiled.querySelector('.modal-dialog .sort-btn') as HTMLButtonElement;
    sortPropostaBtn.click();
    fixture.detectChanges();
    expect(sortPropostaBtn.querySelector('.sort-arrow')?.textContent?.trim()).toBe('↑');
    expect(compiled.querySelector('.modal-dialog tbody tr td')?.textContent?.trim()).toBe('PROP-A');

    sortPropostaBtn.click();
    fixture.detectChanges();
    expect(sortPropostaBtn.querySelector('.sort-arrow')?.textContent?.trim()).toBe('↓');
    expect(compiled.querySelector('.modal-dialog tbody tr td')?.textContent?.trim()).toBe('PROP-B');

    const printSpy = vi.spyOn(window, 'print').mockImplementation(() => {});
    const printBtn = compiled.querySelector('.modal-print-btn') as HTMLButtonElement;
    expect(printBtn?.textContent?.trim()).toBe('Imprimir');
    printBtn.click();
    expect(printSpy).toHaveBeenCalledTimes(1);
    printSpy.mockRestore();

    (compiled.querySelector('.modal-close-btn') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(compiled.querySelector('.modal-backdrop')).toBeNull();
  });

  it('should update visual state immediately when denying a manual task', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    flushInitialLoads([
      {
        userTaskKey: 777,
        processInstanceKey: 100,
        propostaId: 'PROP-NEG-1',
        nomeCliente: 'Carlos Souza',
        cpf: '98765432100',
        rendaMensal: '3200'
      }
    ]);
    fixture.detectChanges();

    const denyBtn = fixture.nativeElement.querySelector('.table-actions .preset-danger') as HTMLButtonElement;
    expect(denyBtn).toBeTruthy();
    denyBtn.click();

    httpMock.expectOne('/propostas/tarefas/777/negar?propostaId=PROP-NEG-1').flush('Tarefa negada: 777');
    httpMock.expectOne('/propostas/historico').flush([]);
    httpMock.expectOne('/propostas/auditoria').flush([]);
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('.feedback-banner strong')?.textContent).toBe('Decisao Registrada');
    expect(compiled.querySelector('.feedback-banner')?.classList.contains('is-decision')).toBe(true);
    expect(compiled.querySelector('.live-status-box')?.classList.contains('is-denied')).toBe(true);
    expect(compiled.querySelector('.live-status-box .endpoint-pill')?.textContent?.trim()).toBe('NEGADA');
    expect(compiled.querySelector('.live-status-box')?.textContent).toContain('Negada pela Mesa');
    expect(compiled.querySelector('.empty-tasks')?.textContent).toContain('Nenhuma proposta aguardando');
    fixture.destroy();
  });
});
