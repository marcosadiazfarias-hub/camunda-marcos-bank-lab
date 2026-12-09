package br.com.itau.conta.adapter.in.web;

import br.com.itau.conta.adapter.out.observability.PropostaMetrics;
import br.com.itau.conta.adapter.out.persistence.AuditoriaEventoEntity;
import br.com.itau.conta.adapter.out.persistence.AuditoriaPersistenceAdapter;
import br.com.itau.conta.adapter.out.persistence.PropostaHistoricoEntity;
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
import java.time.OffsetDateTime;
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

    @Mock
    private AuditoriaPersistenceAdapter auditoriaAdapter;

    @InjectMocks
    private PropostaController controller;

    @Test
    void shouldDelegateReceivedPropostaToPublisherAndReturnAccepted() {
        PropostaConta proposta = new PropostaConta("prop-1", "12345678901", "Maria", new BigDecimal("4200.00"));

        ResponseEntity<String> response = controller.receberProposta(proposta);

        verify(publisher).publicarPropostaRecebida(proposta);
        verify(auditoriaAdapter).registrarRecebimento(proposta);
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
        verify(auditoriaAdapter).registrarErroPublicacao(proposta, "Publish error");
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
    void shouldListPendingManualTasksApproveAndDenyTask() {
        TarefaManualResponse tarefa = new TarefaManualResponse(50L, 10L, "prop-2", "Carlos", "98765432100", "3200");
        when(processoAdapter.listarTarefasManuais()).thenReturn(List.of(tarefa));

        ResponseEntity<List<TarefaManualResponse>> listResponse = controller.listarTarefas();
        ResponseEntity<String> approveResponse = controller.aprovarTarefa(50L, "prop-2");
        ResponseEntity<String> denyResponse = controller.negarTarefa(50L, "prop-2");

        assertThat(listResponse.getBody()).containsExactly(tarefa);
        verify(processoAdapter).aprovarTarefaManual(50L);
        verify(auditoriaAdapter).registrarDecisaoManual("prop-2", 50L, true);
        verify(processoAdapter).negarTarefaManual(50L);
        verify(auditoriaAdapter).registrarDecisaoManual("prop-2", 50L, false);
        assertThat(approveResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(approveResponse.getBody()).isEqualTo("Tarefa aprovada: 50");
        assertThat(denyResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(denyResponse.getBody()).isEqualTo("Tarefa negada: 50");
    }

    @Test
    void shouldReturnPersistedHistoricoAndAuditoria() {
        PropostaHistoricoEntity hist = new PropostaHistoricoEntity(
                "prop-1", "123.***.***-01", "Maria", BigDecimal.TEN, "RECEBIDA", OffsetDateTime.now());
        AuditoriaEventoEntity ev = new AuditoriaEventoEntity(
                "prop-1", "PROPOSTA_RECEBIDA", "Detalhe", "corr-1", OffsetDateTime.now());
        when(auditoriaAdapter.listarHistorico()).thenReturn(List.of(hist));
        when(auditoriaAdapter.listarAuditoria("prop-1")).thenReturn(List.of(ev));
        when(auditoriaAdapter.listarAuditoria(null)).thenReturn(List.of(ev));
        when(auditoriaAdapter.listarAuditoria("   ")).thenReturn(List.of(ev));

        assertThat(controller.listarHistorico().getBody()).containsExactly(hist);
        assertThat(controller.listarAuditoria("prop-1").getBody()).containsExactly(ev);
        assertThat(controller.listarAuditoria(null).getBody()).containsExactly(ev);
        assertThat(controller.listarAuditoria("   ").getBody()).containsExactly(ev);

        assertThatThrownBy(() -> controller.consultarStatus(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.consultarStatus("bad id!"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.aprovarTarefa(0L, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
