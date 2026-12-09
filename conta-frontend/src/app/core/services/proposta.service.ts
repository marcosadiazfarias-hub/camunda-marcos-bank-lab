import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, of } from 'rxjs';
import {
  FluxoPrevisto,
  PropostaConta,
  PropostaStatusResponse,
  TarefaManualResponse
} from '../models/proposta.model';
import { sanitizeDigits } from '../validators/cpf.validator';

export interface PropostaEnvioResultado {
  sucesso: boolean;
  statusHttp: number;
  mensagem: string;
}

@Injectable({
  providedIn: 'root'
})
export class PropostaService {
  private readonly http = inject(HttpClient);
  private readonly endpoint = '/propostas';

  enviarProposta(proposta: PropostaConta): Observable<PropostaEnvioResultado> {
    const payload: PropostaConta = {
      ...proposta,
      cpf: sanitizeDigits(proposta.cpf),
      nomeCliente: proposta.nomeCliente.trim(),
      propostaId: proposta.propostaId.trim()
    };

    return this.http
      .post(this.endpoint, payload, { responseType: 'text', observe: 'response' })
      .pipe(
        map((res) => ({
          sucesso: true,
          statusHttp: res.status,
          mensagem: res.body ?? `Proposta enviada ao Zeebe: ${payload.propostaId}`
        })),
        catchError((error: HttpErrorResponse) => {
          const mensagemErro =
            error.status === 0
              ? 'Orquestrador indisponivel em http://localhost:8090. Verifique o backend Spring Boot.'
              : error.status >= 500
                ? 'Proposta rejeitada ou duplicada no broker Camunda (verifique idempotencia do propostaId).'
                : `Erro na requisicao (${error.status}).`;

          return of({
            sucesso: false,
            statusHttp: error.status || 503,
            mensagem: mensagemErro
          });
        })
      );
  }

  consultarStatus(propostaId: string): Observable<PropostaStatusResponse | null> {
    return this.http
      .get<PropostaStatusResponse>(`${this.endpoint}/${encodeURIComponent(propostaId)}/status`)
      .pipe(catchError(() => of(null)));
  }

  listarTarefas(): Observable<TarefaManualResponse[]> {
    return this.http
      .get<TarefaManualResponse[]>(`${this.endpoint}/tarefas`)
      .pipe(catchError(() => of([])));
  }

  aprovarTarefa(userTaskKey: number): Observable<boolean> {
    return this.http
      .post(`${this.endpoint}/tarefas/${userTaskKey}/aprovar`, {}, { responseType: 'text' })
      .pipe(
        map(() => true),
        catchError(() => of(false))
      );
  }

  preverFluxoBpmn(cpf: string, rendaMensal: number): FluxoPrevisto {
    const digits = sanitizeDigits(cpf);
    if (digits.startsWith('000')) {
      return 'FRAUDE_DETECTADA';
    }
    return rendaMensal >= 5000 ? 'APROVACAO_AUTOMATICA' : 'MESA_MANUAL';
  }
}
