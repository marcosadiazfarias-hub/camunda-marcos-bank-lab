package br.com.itau.conta.adapter.in.zeebe;

import br.com.itau.conta.adapter.out.observability.PropostaMetrics;
import br.com.itau.conta.adapter.out.persistence.AuditoriaPersistenceAdapter;
import br.com.itau.conta.domain.exception.FraudeDetectadaException;
import br.com.itau.conta.domain.model.PropostaConta;
import br.com.itau.conta.domain.usecase.ValidarFraudeUseCase;
import io.camunda.client.annotation.JobWorker;
import io.camunda.client.api.response.ActivatedJob;
import io.camunda.client.api.worker.JobClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

@Component
public class ValidarFraudeWorker {

    private static final Logger log = LoggerFactory.getLogger(ValidarFraudeWorker.class);

    private final ValidarFraudeUseCase useCase;
    private final PropostaMetrics metrics;
    private final AuditoriaPersistenceAdapter auditoriaAdapter;

    public ValidarFraudeWorker(
            ValidarFraudeUseCase useCase,
            PropostaMetrics metrics,
            AuditoriaPersistenceAdapter auditoriaAdapter) {
        this.useCase = useCase;
        this.metrics = metrics;
        this.auditoriaAdapter = auditoriaAdapter;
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
            auditoriaAdapter.registrarAntifraudeAprovado(proposta.propostaId(), proposta.rendaMensal());
            log.info("Antifraude aprovado jobKey={} propostaId={}", job.getKey(), proposta.propostaId());
            client.newCompleteCommand(job.getKey())
                    .variables(Map.of("antifraudeOk", true))
                    .send()
                    .join();
        } catch (FraudeDetectadaException ex) {
            metrics.registrarFraudeDetectada();
            auditoriaAdapter.registrarFraudeDetectada(proposta.propostaId(), ex.getMessage());
            log.warn("Fraude detectada jobKey={} propostaId={}", job.getKey(), proposta.propostaId());
            client.newThrowErrorCommand(job.getKey())
                    .errorCode("FRAUDE_DETECTADA")
                    .errorMessage(ex.getMessage())
                    .send()
                    .join();
        }
    }
}
