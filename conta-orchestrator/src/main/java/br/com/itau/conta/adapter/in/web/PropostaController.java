package br.com.itau.conta.adapter.in.web;

import br.com.itau.conta.adapter.out.observability.PropostaMetrics;
import br.com.itau.conta.adapter.out.zeebe.CamundaProcessoAdapter;
import br.com.itau.conta.adapter.out.zeebe.ZeebePropostaPublisher;
import br.com.itau.conta.domain.model.PropostaConta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/propostas")
public class PropostaController {

    private static final Logger log = LoggerFactory.getLogger(PropostaController.class);

    private final ZeebePropostaPublisher publisher;
    private final CamundaProcessoAdapter processoAdapter;
    private final PropostaMetrics metrics;

    public PropostaController(
            ZeebePropostaPublisher publisher,
            CamundaProcessoAdapter processoAdapter,
            PropostaMetrics metrics) {
        this.publisher = publisher;
        this.processoAdapter = processoAdapter;
        this.metrics = metrics;
    }

    @PostMapping
    public ResponseEntity<String> receberProposta(@RequestBody PropostaConta proposta) {
        log.info("Recebendo proposta id={} renda={}", proposta.propostaId(), proposta.rendaMensal());
        try {
            publisher.publicarPropostaRecebida(proposta);
            metrics.registrarPropostaRecebida("aceita");
            return ResponseEntity.accepted().body("Proposta enviada ao Zeebe: " + proposta.propostaId());
        } catch (RuntimeException ex) {
            metrics.registrarPropostaRecebida("erro");
            log.warn("Falha ao publicar proposta id={}: {}", proposta.propostaId(), ex.getMessage());
            throw ex;
        }
    }

    @GetMapping("/{propostaId}/status")
    public ResponseEntity<PropostaStatusResponse> consultarStatus(@PathVariable String propostaId) {
        return ResponseEntity.ok(processoAdapter.consultarStatus(propostaId));
    }

    @GetMapping("/tarefas")
    public ResponseEntity<List<TarefaManualResponse>> listarTarefas() {
        return ResponseEntity.ok(processoAdapter.listarTarefasManuais());
    }

    @PostMapping("/tarefas/{userTaskKey}/aprovar")
    public ResponseEntity<String> aprovarTarefa(@PathVariable long userTaskKey) {
        log.info("Aprovando tarefa manual userTaskKey={}", userTaskKey);
        processoAdapter.aprovarTarefaManual(userTaskKey);
        return ResponseEntity.ok("Tarefa aprovada: " + userTaskKey);
    }
}
