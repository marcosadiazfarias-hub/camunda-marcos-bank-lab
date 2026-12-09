package br.com.itau.conta.e2e;

import br.com.itau.conta.domain.model.PropostaConta;
import br.com.itau.conta.domain.usecase.EfetivarContaUseCase;
import br.com.itau.conta.domain.usecase.ValidarFraudeUseCase;
import io.camunda.client.CamundaClient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

@Tag("e2e")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "camunda.client.enabled=true",
                "camunda.client.mode=self-managed",
                "camunda.client.grpc-address=http://localhost:26500",
                "camunda.client.rest-address=http://localhost:8080",
                "camunda.client.auth.method=none"
        }
)
class PropostaE2ETest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private CamundaClient camundaClient;

    @MockitoSpyBean
    private ValidarFraudeUseCase validarFraudeUseCase;

    @MockitoSpyBean
    private EfetivarContaUseCase efetivarContaUseCase;

    @BeforeAll
    void deployBpmnProcess() {
        Path bpmnPath = Path.of("../abertura-conta-bancaria.bpmn").toAbsolutePath().normalize();
        if (!Files.exists(bpmnPath)) {
            bpmnPath = Path.of("abertura-conta-bancaria.bpmn").toAbsolutePath().normalize();
        }
        assertThat(bpmnPath).exists();

        var deployment = camundaClient.newDeployResourceCommand()
                .addResourceFile(bpmnPath.toString())
                .send()
                .join();

        assertThat(deployment.getProcesses())
                .extracting(p -> p.getBpmnProcessId())
                .contains("abertura-conta-bancaria");
    }

    @Test
    void shouldCompleteAutomaticApprovalFlowEndToEnd() {
        String propostaId = "e2e-ok-" + UUID.randomUUID();
        PropostaConta proposta = new PropostaConta(
                propostaId,
                "12345678901",
                "Cliente E2E Aprovado",
                new BigDecimal("7500.00")
        );

        ResponseEntity<String> response = restTemplate.postForEntity("/propostas", proposta, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getBody()).isEqualTo("Proposta enviada ao Zeebe: " + propostaId);

        verify(validarFraudeUseCase, timeout(15_000))
                .validar(argThat(p -> propostaId.equals(p.propostaId())));
        verify(efetivarContaUseCase, timeout(15_000))
                .efetivar(argThat(p -> propostaId.equals(p.propostaId())));
    }

    @Test
    void shouldRejectPropostaWhenFraudIsDetectedEndToEnd() {
        String propostaId = "e2e-fraude-" + UUID.randomUUID();
        PropostaConta proposta = new PropostaConta(
                propostaId,
                "00099988877",
                "Cliente E2E Fraude",
                new BigDecimal("9000.00")
        );

        ResponseEntity<String> response = restTemplate.postForEntity("/propostas", proposta, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        verify(validarFraudeUseCase, timeout(15_000))
                .validar(argThat(p -> propostaId.equals(p.propostaId())));
        verify(efetivarContaUseCase, after(3_000).never())
                .efetivar(argThat(p -> propostaId.equals(p.propostaId())));
    }

    @Test
    void shouldEnforceIdempotencyForDuplicateMessageId() {
        String propostaId = "e2e-idem-" + UUID.randomUUID();
        PropostaConta proposta = new PropostaConta(
                propostaId,
                "98765432100",
                "Cliente E2E Idempotente",
                new BigDecimal("6000.00")
        );

        ResponseEntity<String> first = restTemplate.postForEntity("/propostas", proposta, String.class);
        ResponseEntity<String> second = restTemplate.postForEntity("/propostas", proposta, String.class);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);

        verify(efetivarContaUseCase, timeout(15_000).times(1))
                .efetivar(argThat(p -> propostaId.equals(p.propostaId())));
        verify(validarFraudeUseCase, after(2_000).times(1))
                .validar(argThat(p -> propostaId.equals(p.propostaId())));
    }
}
