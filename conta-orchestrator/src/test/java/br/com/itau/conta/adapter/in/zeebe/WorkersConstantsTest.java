package br.com.itau.conta.adapter.in.zeebe;

import br.com.itau.conta.adapter.out.observability.PropostaMetrics;
import br.com.itau.conta.adapter.out.persistence.AuditoriaPersistenceAdapter;
import br.com.itau.conta.domain.exception.FraudeDetectadaException;
import br.com.itau.conta.domain.model.PropostaConta;
import br.com.itau.conta.domain.usecase.EfetivarContaUseCase;
import br.com.itau.conta.domain.usecase.ValidarFraudeUseCase;
import io.camunda.client.api.CamundaFuture;
import io.camunda.client.api.command.CompleteJobCommandStep1;
import io.camunda.client.api.command.ThrowErrorCommandStep1;
import io.camunda.client.api.command.ThrowErrorCommandStep1.ThrowErrorCommandStep2;
import io.camunda.client.api.response.ActivatedJob;
import io.camunda.client.api.response.CompleteJobResponse;
import io.camunda.client.api.response.ThrowErrorResponse;
import io.camunda.client.api.worker.JobClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkersConstantsTest {

    @Mock
    private EfetivarContaUseCase efetivarContaUseCase;

    @Mock
    private ValidarFraudeUseCase validarFraudeUseCase;

    @Mock
    private ActivatedJob job;

    @Mock
    private JobClient jobClient;

    @Mock
    private PropostaMetrics metrics;

    @Mock
    private AuditoriaPersistenceAdapter auditoriaAdapter;

    @Test
    void shouldHandleEfetivarContaWorkerAndReturnAccountDetails() {
        EfetivarContaWorker worker = new EfetivarContaWorker(efetivarContaUseCase, metrics, auditoriaAdapter);
        when(job.getVariablesAsMap()).thenReturn(Map.of(
                "propostaId", "prop-10",
                "cpf", "12345678901",
                "nomeCliente", "Carlos",
                "rendaMensal", "6000.00"
        ));
        when(efetivarContaUseCase.efetivar(any(PropostaConta.class))).thenReturn("341-ABCD1234");

        Map<String, Object> result = worker.handle(job);

        assertThat(result).containsEntry("numeroConta", "341-ABCD1234")
                .containsEntry("statusFinal", "CONTA_ABERTA");
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldCompleteJobWhenValidarFraudeSucceeds() {
        ValidarFraudeWorker worker = new ValidarFraudeWorker(validarFraudeUseCase, metrics, auditoriaAdapter);
        CompleteJobCommandStep1 completeStep = mock(CompleteJobCommandStep1.class);
        CamundaFuture<CompleteJobResponse> future = mock(CamundaFuture.class);

        when(job.getKey()).thenReturn(99L);
        when(job.getVariablesAsMap()).thenReturn(Map.of(
                "propostaId", "prop-11",
                "cpf", "12345678901",
                "nomeCliente", "Carlos",
                "rendaMensal", 6000.00
        ));
        when(jobClient.newCompleteCommand(99L)).thenReturn(completeStep);
        when(completeStep.variables(Map.of("antifraudeOk", true))).thenReturn(completeStep);
        when(completeStep.send()).thenReturn(future);

        worker.handle(jobClient, job);

        verify(validarFraudeUseCase).validar(new PropostaConta("prop-11", "12345678901", "Carlos", new BigDecimal("6000.0")));
        verify(completeStep).send();
        verify(future).join();
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldThrowZeebeBpmnErrorWhenFraudeDetectada() {
        ValidarFraudeWorker worker = new ValidarFraudeWorker(validarFraudeUseCase, metrics, auditoriaAdapter);
        ThrowErrorCommandStep1 errorStep1 = mock(ThrowErrorCommandStep1.class);
        ThrowErrorCommandStep2 errorStep2 = mock(ThrowErrorCommandStep2.class);
        CamundaFuture<ThrowErrorResponse> future = mock(CamundaFuture.class);

        when(job.getKey()).thenReturn(100L);
        when(job.getVariablesAsMap()).thenReturn(Map.of(
                "propostaId", "prop-12",
                "cpf", "00012345678",
                "nomeCliente", "Fraude",
                "rendaMensal", "1000.00"
        ));
        doThrow(new FraudeDetectadaException("CPF bloqueado"))
                .when(validarFraudeUseCase).validar(any(PropostaConta.class));
        when(jobClient.newThrowErrorCommand(100L)).thenReturn(errorStep1);
        when(errorStep1.errorCode("FRAUDE_DETECTADA")).thenReturn(errorStep2);
        when(errorStep2.errorMessage("CPF bloqueado")).thenReturn(errorStep2);
        when(errorStep2.send()).thenReturn(future);

        worker.handle(jobClient, job);

        verify(errorStep1).errorCode("FRAUDE_DETECTADA");
        verify(errorStep2).errorMessage("CPF bloqueado");
        verify(errorStep2).send();
        verify(future).join();
    }
}
