package br.com.itau.conta.adapter.in.web;

import br.com.itau.conta.adapter.out.observability.PropostaMetrics;
import br.com.itau.conta.adapter.out.persistence.AuditoriaEventoEntity;
import br.com.itau.conta.adapter.out.persistence.AuditoriaPersistenceAdapter;
import br.com.itau.conta.adapter.out.persistence.PropostaHistoricoEntity;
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
    private final AuditoriaPersistenceAdapter auditoriaAdapter;

    public PropostaController(
            ZeebePropostaPublisher publisher,
            CamundaProcessoAdapter processoAdapter,
            PropostaMetrics metrics,
            AuditoriaPersistenceAdapter auditoriaAdapter) {
        this.publisher = publisher;
        this.processoAdapter = processoAdapter;
        this.metrics = metrics;
        this.auditoriaAdapter = auditoriaAdapter;
    }

    @PostMapping
    public ResponseEntity<String> receberProposta(@RequestBody PropostaConta proposta) {
        log.info("Recebendo proposta id={} renda={}", proposta.propostaId(), proposta.rendaMensal());
        try {
            publisher.publicarPropostaRecebida(proposta);
            metrics.registrarPropostaRecebida("aceita");
            auditoriaAdapter.registrarRecebimento(proposta);
            return ResponseEntity.accepted().body("Proposta enviada ao Zeebe: " + proposta.propostaId());
        } catch (RuntimeException ex) {
            metrics.registrarPropostaRecebida("erro");
            auditoriaAdapter.registrarErroPublicacao(proposta, ex.getMessage());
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
    public ResponseEntity<String> aprovarTarefa(
            @PathVariable long userTaskKey,
            @RequestParam(required = false) String propostaId) {
        log.info("Aprovando tarefa manual userTaskKey={}", userTaskKey);
        processoAdapter.aprovarTarefaManual(userTaskKey);
        auditoriaAdapter.registrarDecisaoManual(propostaId, userTaskKey, true);
        return ResponseEntity.ok("Tarefa aprovada: " + userTaskKey);
    }

    @PostMapping("/tarefas/{userTaskKey}/negar")
    public ResponseEntity<String> negarTarefa(
            @PathVariable long userTaskKey,
            @RequestParam(required = false) String propostaId) {
        log.info("Negando tarefa manual userTaskKey={}", userTaskKey);
        processoAdapter.negarTarefaManual(userTaskKey);
        auditoriaAdapter.registrarDecisaoManual(propostaId, userTaskKey, false);
        return ResponseEntity.ok("Tarefa negada: " + userTaskKey);
    }

    @GetMapping("/historico")
    public ResponseEntity<List<PropostaHistoricoEntity>> listarHistorico() {
        return ResponseEntity.ok(auditoriaAdapter.listarHistorico());
    }

    @GetMapping("/auditoria")
    public ResponseEntity<List<AuditoriaEventoEntity>> listarAuditoria(
            @RequestParam(required = false) String propostaId) {
        return ResponseEntity.ok(auditoriaAdapter.listarAuditoria(propostaId));
    }
}
