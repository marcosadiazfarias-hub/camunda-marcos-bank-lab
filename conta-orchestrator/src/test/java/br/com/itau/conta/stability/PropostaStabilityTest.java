package br.com.itau.conta.stability;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.CamundaFuture;
import io.camunda.client.api.command.PublishMessageCommandStep1;
import io.camunda.client.api.command.PublishMessageCommandStep1.PublishMessageCommandStep2;
import io.camunda.client.api.command.PublishMessageCommandStep1.PublishMessageCommandStep3;
import io.camunda.client.api.response.PublishMessageResponse;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "camunda.client.enabled=false")
@AutoConfigureMockMvc
class PropostaStabilityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CamundaClient camundaClient;

    private CamundaFuture<PublishMessageResponse> future;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUpCamundaMock() {
        PublishMessageCommandStep1 step1 = mock(PublishMessageCommandStep1.class);
        PublishMessageCommandStep2 step2 = mock(PublishMessageCommandStep2.class);
        PublishMessageCommandStep3 step3 = mock(PublishMessageCommandStep3.class);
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
    void shouldHandleConcurrentBurstOfRequestsWithoutDrops() throws Exception {
        int totalRequests = 50;
        CountDownLatch startGate = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();

        for (int i = 0; i < totalRequests; i++) {
            final int index = i;
            tasks.add(() -> {
                startGate.await();
                String payload = """
                        {
                          "propostaId": "burst-%d",
                          "cpf": "12345678901",
                          "nomeCliente": "Cliente %d",
                          "rendaMensal": 4500.00
                        }
                        """.formatted(index, index);
                return mockMvc.perform(post("/propostas")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });
        }

        try (ExecutorService executor = Executors.newFixedThreadPool(10)) {
            List<Future<Integer>> results = tasks.stream()
                    .map(executor::submit)
                    .toList();
            startGate.countDown();

            for (Future<Integer> result : results) {
                assertThat(result.get(15, TimeUnit.SECONDS)).isEqualTo(202);
            }
        }

        verify(camundaClient, times(totalRequests)).newPublishMessageCommand();
    }

    @Test
    void shouldRemainStableOverRepeatedSequentialRequests() throws Exception {
        int iterations = 100;
        for (int i = 0; i < iterations; i++) {
            String payload = """
                    {
                      "propostaId": "seq-%d",
                      "cpf": "98765432100",
                      "nomeCliente": "Sequencial %d",
                      "rendaMensal": 8200.50
                    }
                    """.formatted(i, i);

            mockMvc.perform(post("/propostas")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isAccepted());
        }

        verify(camundaClient, times(iterations)).newPublishMessageCommand();
    }

    @Test
    void shouldRecoverCleanlyAfterTransientCamundaFailure() throws Exception {
        when(future.join())
                .thenThrow(new CompletionException(new RuntimeException("Transient timeout")))
                .thenReturn(mock(PublishMessageResponse.class));

        String payload = """
                {
                  "propostaId": "recover-1",
                  "cpf": "12345678901",
                  "nomeCliente": "Recuperacao",
                  "rendaMensal": 3200.00
                }
                """;

        assertThatThrownBy(() -> mockMvc.perform(post("/propostas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)))
                .isInstanceOf(ServletException.class)
                .hasRootCauseMessage("Transient timeout");

        mockMvc.perform(post("/propostas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isAccepted());
    }
}
