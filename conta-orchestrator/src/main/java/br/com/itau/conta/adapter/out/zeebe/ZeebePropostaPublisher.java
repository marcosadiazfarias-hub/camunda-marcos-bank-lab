package br.com.itau.conta.adapter.out.zeebe;

import br.com.itau.conta.domain.model.PropostaConta;
import io.camunda.client.CamundaClient;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;

@Component
public class ZeebePropostaPublisher {

    private final CamundaClient camundaClient;

    public ZeebePropostaPublisher(CamundaClient camundaClient) {
        this.camundaClient = camundaClient;
    }

    public void publicarPropostaRecebida(PropostaConta proposta) {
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
    }
}