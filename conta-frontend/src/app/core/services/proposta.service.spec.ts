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
});
