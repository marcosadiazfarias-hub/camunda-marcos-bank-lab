package br.com.itau.conta.adapter.in.zeebe;

import br.com.itau.conta.domain.exception.FraudeDetectadaException;
import br.com.itau.conta.domain.model.PropostaConta;
import br.com.itau.conta.domain.usecase.ValidarFraudeUseCase;
import io.camunda.client.annotation.JobWorker;
import io.camunda.client.api.response.ActivatedJob;
import io.camunda.client.api.worker.JobClient;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

@Component
public class ValidarFraudeWorker {

    private final ValidarFraudeUseCase useCase;

    public ValidarFraudeWorker(ValidarFraudeUseCase useCase) {
        this.useCase = useCase;
    }

    @JobWorker(type = "validar-fraude", autoComplete = false)
    public void handle(JobClient client, ActivatedJob job) {
        Map<String, Object> vars = job.getVariablesAsMap();
        PropostaConta proposta = new PropostaConta(
                (String) vars.get("propostaId"),
                (String) vars.get("cpf"),
                (String) vars.get("nomeCliente"),
                new BigDecimal(vars.get("rendaMensal").toString())
        );

        try {
            useCase.validar(proposta);
            client.newCompleteCommand(job.getKey())
                    .variables(Map.of("antifraudeOk", true))
                    .send()
                    .join();
        } catch (FraudeDetectadaException ex) {
            client.newThrowErrorCommand(job.getKey())
                    .errorCode("FRAUDE_DETECTADA")
                    .errorMessage(ex.getMessage())
                    .send()
                    .join();
        }
    }
}