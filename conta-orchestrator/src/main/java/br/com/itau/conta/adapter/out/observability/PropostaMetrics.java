package br.com.itau.conta.adapter.out.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class PropostaMetrics {

    private final MeterRegistry registry;

    public PropostaMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void registrarPropostaRecebida(String status) {
        registry.counter("propostas.recebidas.total", "status", status).increment();
    }

    public void registrarFraudeDetectada() {
        registry.counter("propostas.fraude.detectada.total").increment();
    }

    public void registrarContaEfetivada() {
        registry.counter("propostas.efetivadas.total").increment();
    }

    public void registrarDuracaoPublicacao(long durationNanos) {
        Timer.builder("propostas.publicacao.duracao")
                .description("Tempo de publicacao da proposta no broker Camunda")
                .register(registry)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }
}
