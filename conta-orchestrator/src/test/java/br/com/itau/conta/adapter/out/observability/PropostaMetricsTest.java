package br.com.itau.conta.adapter.out.observability;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PropostaMetricsTest {

    @Test
    void shouldRecordCountersAndPublishTimer() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        PropostaMetrics metrics = new PropostaMetrics(registry);

        metrics.registrarPropostaRecebida("aceita");
        metrics.registrarPropostaRecebida("erro");
        metrics.registrarFraudeDetectada();
        metrics.registrarContaEfetivada();
        metrics.registrarDuracaoPublicacao(5_000_000L);

        assertThat(registry.get("propostas.recebidas.total").tag("status", "aceita").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("propostas.recebidas.total").tag("status", "erro").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("propostas.fraude.detectada.total").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("propostas.efetivadas.total").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("propostas.publicacao.duracao").timer().count()).isEqualTo(1L);
    }
}
