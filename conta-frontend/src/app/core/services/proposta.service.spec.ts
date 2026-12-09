import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PropostaService } from './proposta.service';

describe('PropostaService', () => {
  let service: PropostaService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    service = TestBed.inject(PropostaService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should predict BPMN flows based on CPF and income', () => {
    expect(service.preverFluxoBpmn('000.111.222-33', 15000)).toBe('FRAUDE_DETECTADA');
    expect(service.preverFluxoBpmn('123.456.789-01', 5000)).toBe('APROVACAO_AUTOMATICA');
    expect(service.preverFluxoBpmn('123.456.789-01', 3200)).toBe('MESA_MANUAL');
  });

  it('should send sanitized proposta payload to /propostas', () => {
    let resultadoSucesso = false;
    service
      .enviarProposta({
        propostaId: 'PROP-100',
        cpf: '123.456.789-01',
        nomeCliente: '  Ana Silva  ',
        rendaMensal: 8000
      })
      .subscribe((res) => {
        resultadoSucesso = res.sucesso;
        expect(res.statusHttp).toBe(202);
      });

    const req = httpMock.expectOne('/propostas');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      propostaId: 'PROP-100',
      cpf: '12345678901',
      nomeCliente: 'Ana Silva',
      rendaMensal: 8000
    });
    req.flush('Proposta enviada ao Zeebe: PROP-100', { status: 202, statusText: 'Accepted' });
    expect(resultadoSucesso).toBe(true);
  });

  it('should call approve and deny task endpoints', () => {
    let approved = false;
    let denied = false;

    service.aprovarTarefa(10).subscribe((ok) => (approved = ok));
    const approveReq = httpMock.expectOne('/propostas/tarefas/10/aprovar');
    expect(approveReq.request.method).toBe('POST');
    approveReq.flush('Tarefa aprovada: 10');

    service.negarTarefa(11).subscribe((ok) => (denied = ok));
    const denyReq = httpMock.expectOne('/propostas/tarefas/11/negar');
    expect(denyReq.request.method).toBe('POST');
    denyReq.flush('Tarefa negada: 11');

    expect(approved).toBe(true);
    expect(denied).toBe(true);
  });

  it('should fetch persisted historico and auditoria', () => {
    let historicoCount = 0;
    let auditoriaCount = 0;

    service.listarHistoricoPersistido().subscribe((items) => (historicoCount = items.length));
    httpMock.expectOne('/propostas/historico').flush([
      {
        propostaId: 'PROP-1',
        cpfMascarado: '123.***.***-01',
        nomeCliente: 'Ana',
        rendaMensal: 8000,
        status: 'CONTA_ABERTA',
        numeroConta: '341-1234ABCD',
        criadoEm: '2026-12-09T10:00:00Z',
        atualizadoEm: '2026-12-09T10:00:05Z'
      }
    ]);

    service.listarAuditoria('PROP-1').subscribe((events) => (auditoriaCount = events.length));
    httpMock.expectOne('/propostas/auditoria?propostaId=PROP-1').flush([
      {
        id: 1,
        propostaId: 'PROP-1',
        evento: 'CONTA_EFETIVADA',
        detalhe: 'Conta aberta: 341-1234ABCD',
        correlationId: 'corr-1',
        ocorridoEm: '2026-12-09T10:00:05Z'
      }
    ]);

    expect(historicoCount).toBe(1);
    expect(auditoriaCount).toBe(1);
  });
});
