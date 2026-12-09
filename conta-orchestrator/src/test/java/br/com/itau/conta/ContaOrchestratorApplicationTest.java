package br.com.itau.conta;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ContaOrchestratorApplicationTest {

    @Test
    void shouldRunApplicationMainWithoutWebServer() {
        ContaOrchestratorApplication app = new ContaOrchestratorApplication();
        assertThat(app).isNotNull();

        ContaOrchestratorApplication.main(new String[]{
                "--spring.main.web-application-type=none",
                "--camunda.client.worker.defaults.enabled=false"
        });
    }
}
