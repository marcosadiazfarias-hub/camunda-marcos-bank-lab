package br.com.itau.conta.integration;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.CamundaFuture;
import io.camunda.client.api.command.PublishMessageCommandStep1;
import io.camunda.client.api.command.PublishMessageCommandStep1.PublishMessageCommandStep2;
import io.camunda.client.api.command.PublishMessageCommandStep1.PublishMessageCommandStep3;
import io.camunda.client.api.response.PublishMessageResponse;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "camunda.client.enabled=false")
@AutoConfigureMockMvc
class PropostaControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CamundaClient camundaClient;

    private PublishMessageCommandStep1 step1;
    private PublishMessageCommandStep2 step2;
    private PublishMessageCommandStep3 step3;
    private CamundaFuture<PublishMessageResponse> future;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUpCamundaMock() {
        step1 = mock(PublishMessageCommandStep1.class);
        step2 = mock(PublishMessageCommandStep2.class);
        step3 = mock(PublishMessageCommandStep3.class);
        future = mock(CamundaFuture.class);

        when(camundaClient.newPublishMessageCommand()).thenReturn(step1);
        when(step1.messageName(anyString())).thenReturn(step2);
        when(step2.correlationKey(anyString())).thenReturn(step3);
        when(step3.messageId(any())).thenReturn(step3);
        when(step3.timeToLive(any(Duration.class))).thenReturn(step3);
        when(step3.variables(any(Map.class))).thenReturn(step3);
        when(step3.send()).thenReturn(future);
        when(future.join()).thenReturn(mock(PublishMessageResponse.class));
    }

    @Test
    void shouldAcceptValidPropostaAndPublishToCamunda() throws Exception {
        String payload = """
                {
                  "propostaId": "prop-int-001",
                  "cpf": "12345678901",
                  "nomeCliente": "Maria Silva",
                  "rendaMensal": 12500.75
                }
                """;

        mockMvc.perform(post("/propostas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted())
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(content().string("Proposta enviada ao Zeebe: prop-int-001"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(step1).messageName("msg_proposta_recebida");
        verify(step2).correlationKey("prop-int-001");
        verify(step3).messageId("prop-int-001");
        verify(step3).timeToLive(Duration.ofHours(24));
        verify(step3).variables(captor.capture());

        Map<String, Object> published = captor.getValue();
        assertThat(published.get("propostaId")).isEqualTo("prop-int-001");
        assertThat(published.get("cpf")).isEqualTo("12345678901");
        assertThat(published.get("nomeCliente")).isEqualTo("Maria Silva");
        assertThat((BigDecimal) published.get("rendaMensal")).isEqualByComparingTo(new BigDecimal("12500.75"));
    }

    @Test
    void shouldReturnBadRequestOnMalformedJson() throws Exception {
        mockMvc.perform(post("/propostas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnMethodNotAllowedOnGetPropostas() throws Exception {
        mockMvc.perform(get("/propostas"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void shouldReturnUnsupportedMediaTypeForPlainText() throws Exception {
        mockMvc.perform(post("/propostas")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("propostaId=1"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void shouldPropagateExceptionWhenCamundaBrokerFails() {
        when(future.join()).thenThrow(new CompletionException(new RuntimeException("Zeebe unreachable")));

        String payload = """
                {
                  "propostaId": "prop-int-err",
                  "cpf": "12345678901",
                  "nomeCliente": "Joao",
                  "rendaMensal": 1000.00
                }
                """;

        assertThatThrownBy(() -> mockMvc.perform(post("/propostas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)))
                .isInstanceOf(ServletException.class)
                .hasRootCauseMessage("Zeebe unreachable");
    }

    @Test
    void shouldExposeActuatorMetricsEndpoint() throws Exception {
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Correlation-Id"));
    }

    @Test
    void shouldPersistAndReturnHistoricoAndAuditoriaEndpoints() throws Exception {
        String payload = """
                {
                  "propostaId": "prop-audit-int",
                  "cpf": "12345678901",
                  "nomeCliente": "Auditoria Teste",
                  "rendaMensal": 7000.00
                }
                """;

        mockMvc.perform(post("/propostas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted());

        mockMvc.perform(get("/propostas/historico"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("prop-audit-int")));

        mockMvc.perform(get("/propostas/auditoria").param("propostaId", "prop-audit-int"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("PROPOSTA_RECEBIDA")));
    }
}
