package br.com.itau.conta.adapter.in.web;

import br.com.itau.conta.adapter.out.zeebe.CamundaProcessoAdapter;
import br.com.itau.conta.adapter.out.zeebe.ZeebePropostaPublisher;
import br.com.itau.conta.domain.model.PropostaConta;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/propostas")
public class PropostaController {

    private final ZeebePropostaPublisher publisher;
    private final CamundaProcessoAdapter processoAdapter;

    public PropostaController(ZeebePropostaPublisher publisher, CamundaProcessoAdapter processoAdapter) {
        this.publisher = publisher;
        this.processoAdapter = processoAdapter;
    }

    @PostMapping
    public ResponseEntity<String> receberProposta(@RequestBody PropostaConta proposta) {
        publisher.publicarPropostaRecebida(proposta);
        return ResponseEntity.accepted().body("Proposta enviada ao Zeebe: " + proposta.propostaId());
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
        processoAdapter.aprovarTarefaManual(userTaskKey);
        return ResponseEntity.ok("Tarefa aprovada: " + userTaskKey);
    }
}
