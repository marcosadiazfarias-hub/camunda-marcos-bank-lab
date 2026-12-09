package br.com.itau.conta.adapter.in.zeebe;

import br.com.itau.conta.adapter.out.observability.PropostaMetrics;
import br.com.itau.conta.adapter.out.persistence.AuditoriaPersistenceAdapter;
import br.com.itau.conta.domain.model.PropostaConta;
import br.com.itau.conta.domain.usecase.EfetivarContaUseCase;
import io.camunda.client.annotation.JobWorker;
import io.camunda.client.api.response.ActivatedJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

@Component
public class EfetivarContaWorker {

    private static final Logger log = LoggerFactory.getLogger(EfetivarContaWorker.class);

    private final EfetivarContaUseCase useCase;
    private final PropostaMetrics metrics;
    private final AuditoriaPersistenceAdapter auditoriaAdapter;

    public EfetivarContaWorker(
            EfetivarContaUseCase useCase,
            PropostaMetrics metrics,
            AuditoriaPersistenceAdapter auditoriaAdapter) {
        this.useCase = useCase;
        this.metrics = metrics;
        this.auditoriaAdapter = auditoriaAdapter;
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
        metrics.registrarContaEfetivada();
        auditoriaAdapter.registrarContaEfetivada(proposta.propostaId(), numeroConta);
        log.info("Worker efetivar-conta concluido jobKey={} propostaId={} numeroConta={}",
                job.getKey(), proposta.propostaId(), numeroConta);
        return Map.of("numeroConta", numeroConta, "statusFinal", "CONTA_ABERTA");
    }
}
