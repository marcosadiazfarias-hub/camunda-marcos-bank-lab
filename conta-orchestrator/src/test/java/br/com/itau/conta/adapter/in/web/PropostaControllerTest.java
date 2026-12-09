package br.com.itau.conta.adapter.in.web;

import br.com.itau.conta.adapter.out.observability.PropostaMetrics;
import br.com.itau.conta.adapter.out.zeebe.CamundaProcessoAdapter;
import br.com.itau.conta.adapter.out.zeebe.ZeebePropostaPublisher;
import br.com.itau.conta.domain.model.PropostaConta;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PropostaControllerTest {

    @Mock
    private ZeebePropostaPublisher publisher;

    @Mock
    private CamundaProcessoAdapter processoAdapter;

    @Mock
    private PropostaMetrics metrics;

    @InjectMocks
    private PropostaController controller;

    @Test
    void shouldDelegateReceivedPropostaToPublisherAndReturnAccepted() {
        PropostaConta proposta = new PropostaConta("prop-1", "12345678901", "Maria", new BigDecimal("4200.00"));

        ResponseEntity<String> response = controller.receberProposta(proposta);

        verify(publisher).publicarPropostaRecebida(proposta);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getBody()).isEqualTo("Proposta enviada ao Zeebe: prop-1");
    }

    @Test
    void shouldPropagateExceptionWhenPublisherFails() {
        PropostaConta proposta = new PropostaConta("prop-2", "12345678901", "Joao", BigDecimal.TEN);
        doThrow(new RuntimeException("Publish error")).when(publisher).publicarPropostaRecebida(proposta);

        assertThatThrownBy(() -> controller.receberProposta(proposta))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Publish error");
    }

    @Test
    void shouldReturnStatusFromCamundaProcessoAdapter() {
        PropostaStatusResponse status = new PropostaStatusResponse(
                "prop-1", 10L, "COMPLETED", "341-1234ABCD", "CONTA_ABERTA", true, null
        );
        when(processoAdapter.consultarStatus("prop-1")).thenReturn(status);

        ResponseEntity<PropostaStatusResponse> response = controller.consultarStatus("prop-1");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(status);
    }

    @Test
    void shouldListPendingManualTasksAndApproveTask() {
        TarefaManualResponse tarefa = new TarefaManualResponse(50L, 10L, "prop-2", "Carlos", "98765432100", "3200");
        when(processoAdapter.listarTarefasManuais()).thenReturn(List.of(tarefa));

        ResponseEntity<List<TarefaManualResponse>> listResponse = controller.listarTarefas();
        ResponseEntity<String> approveResponse = controller.aprovarTarefa(50L);

        assertThat(listResponse.getBody()).containsExactly(tarefa);
        verify(processoAdapter).aprovarTarefaManual(50L);
        assertThat(approveResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(approveResponse.getBody()).isEqualTo("Tarefa aprovada: 50");
    }
}
