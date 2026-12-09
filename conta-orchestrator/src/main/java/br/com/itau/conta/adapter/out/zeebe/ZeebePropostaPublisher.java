package br.com.itau.conta.adapter.out.zeebe;

import br.com.itau.conta.adapter.out.observability.PropostaMetrics;
import br.com.itau.conta.domain.model.PropostaConta;
import io.camunda.client.CamundaClient;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;

@Component
public class ZeebePropostaPublisher {

    private final CamundaClient camundaClient;
    private final PropostaMetrics metrics;

    public ZeebePropostaPublisher(CamundaClient camundaClient, PropostaMetrics metrics) {
        this.camundaClient = camundaClient;
        this.metrics = metrics;
    }

    public void publicarPropostaRecebida(PropostaConta proposta) {
        long startNanos = System.nanoTime();
        try {
            camundaClient.newPublishMessageCommand()
                    .messageName("msg_proposta_recebida")
                    .correlationKey(proposta.propostaId())
                    .messageId(proposta.propostaId())
                    .timeToLive(Duration.ofHours(24))
                    .variables(Map.of(
                            "propostaId", proposta.propostaId(),
                            "cpf", proposta.cpf(),
                            "nomeCliente", proposta.nomeCliente(),
                            "rendaMensal", proposta.rendaMensal()
                    ))
                    .send()
                    .join();
        } finally {
            metrics.registrarDuracaoPublicacao(System.nanoTime() - startNanos);
        }
    }
}
