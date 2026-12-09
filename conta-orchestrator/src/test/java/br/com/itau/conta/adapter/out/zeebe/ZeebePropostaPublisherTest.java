package br.com.itau.conta.adapter.out.zeebe;

import br.com.itau.conta.adapter.out.observability.PropostaMetrics;
import br.com.itau.conta.domain.model.PropostaConta;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.CamundaFuture;
import io.camunda.client.api.command.PublishMessageCommandStep1;
import io.camunda.client.api.command.PublishMessageCommandStep1.PublishMessageCommandStep2;
import io.camunda.client.api.command.PublishMessageCommandStep1.PublishMessageCommandStep3;
import io.camunda.client.api.response.PublishMessageResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletionException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ZeebePropostaPublisherTest {

    @Mock
    private CamundaClient camundaClient;
    @Mock
    private PublishMessageCommandStep1 step1;
    @Mock
    private PublishMessageCommandStep2 step2;
    @Mock
    private PublishMessageCommandStep3 step3;
    @Mock
    private CamundaFuture<PublishMessageResponse> future;
    @Mock
    private PublishMessageResponse response;
    @Mock
    private PropostaMetrics metrics;

    private ZeebePropostaPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new ZeebePropostaPublisher(camundaClient, metrics);
    }

    @Test
    void shouldPublishMessageToCamundaWithExpectedParameters() {
        PropostaConta proposta = new PropostaConta("prop-123", "12345678901", "Maria", new BigDecimal("5000.00"));
        Map<String, Object> expectedVars = Map.of(
                "propostaId", "prop-123",
                "cpf", "12345678901",
                "nomeCliente", "Maria",
                "rendaMensal", new BigDecimal("5000.00")
        );

        when(camundaClient.newPublishMessageCommand()).thenReturn(step1);
        when(step1.messageName("msg_proposta_recebida")).thenReturn(step2);
        when(step2.correlationKey("prop-123")).thenReturn(step3);
        when(step3.messageId("prop-123")).thenReturn(step3);
        when(step3.timeToLive(Duration.ofHours(24))).thenReturn(step3);
        when(step3.variables(expectedVars)).thenReturn(step3);
        when(step3.send()).thenReturn(future);
        when(future.join()).thenReturn(response);

        publisher.publicarPropostaRecebida(proposta);

        verify(camundaClient).newPublishMessageCommand();
        verify(step1).messageName("msg_proposta_recebida");
        verify(step2).correlationKey("prop-123");
        verify(step3).messageId("prop-123");
        verify(step3).timeToLive(Duration.ofHours(24));
        verify(step3).variables(expectedVars);
        verify(step3).send();
        verify(future).join();
    }

    @Test
    void shouldPropagateExceptionWhenCamundaJoinFails() {
        PropostaConta proposta = new PropostaConta("prop-err", "12345678901", "Joao", BigDecimal.ONE);
        Map<String, Object> expectedVars = Map.of(
                "propostaId", "prop-err",
                "cpf", "12345678901",
                "nomeCliente", "Joao",
                "rendaMensal", BigDecimal.ONE
        );

        when(camundaClient.newPublishMessageCommand()).thenReturn(step1);
        when(step1.messageName("msg_proposta_recebida")).thenReturn(step2);
        when(step2.correlationKey("prop-err")).thenReturn(step3);
        when(step3.messageId("prop-err")).thenReturn(step3);
        when(step3.timeToLive(Duration.ofHours(24))).thenReturn(step3);
        when(step3.variables(expectedVars)).thenReturn(step3);
        when(step3.send()).thenReturn(future);
        when(future.join()).thenThrow(new CompletionException(new RuntimeException("Broker unavailable")));

        assertThatThrownBy(() -> publisher.publicarPropostaRecebida(proposta))
                .isInstanceOf(CompletionException.class)
                .hasMessageContaining("Broker unavailable");
    }

    @Test
    void shouldThrowNullPointerExceptionWhenPropostaIsNull() {
        assertThatThrownBy(() -> publisher.publicarPropostaRecebida(null))
                .isInstanceOf(NullPointerException.class);
    }
}
