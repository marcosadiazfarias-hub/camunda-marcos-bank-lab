package br.com.itau.conta.adapter.in.zeebe;

import br.com.itau.conta.domain.model.PropostaConta;
import br.com.itau.conta.domain.usecase.EfetivarContaUseCase;
import io.camunda.client.annotation.JobWorker;
import io.camunda.client.api.response.ActivatedJob;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

@Component
public class EfetivarContaWorker {

    private final EfetivarContaUseCase useCase;

    public EfetivarContaWorker(EfetivarContaUseCase useCase) {
        this.useCase = useCase;
    }

    @JobWorker(type = "efetivar-conta")
    public Map<String, Object> handle(ActivatedJob job) {
        Map<String, Object> vars = job.getVariablesAsMap();
        PropostaConta proposta = new PropostaConta(
                (String) vars.get("propostaId"),
                (String) vars.get("cpf"),
                (String) vars.get("nomeCliente"),
                new BigDecimal(vars.get("rendaMensal").toString())
        );

        String numeroConta = useCase.efetivar(proposta);
        return Map.of("numeroConta", numeroConta, "statusFinal", "CONTA_ABERTA");
    }
}