package br.com.itau.conta.adapter.out.zeebe;

import br.com.itau.conta.adapter.in.web.PropostaStatusResponse;
import br.com.itau.conta.adapter.in.web.TarefaManualResponse;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.search.enums.UserTaskState;
import io.camunda.client.api.search.response.ProcessInstance;
import io.camunda.client.api.search.response.UserTask;
import io.camunda.client.api.search.response.Variable;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class CamundaProcessoAdapter {

    private final CamundaClient camundaClient;

    public CamundaProcessoAdapter(CamundaClient camundaClient) {
        this.camundaClient = camundaClient;
    }

    public PropostaStatusResponse consultarStatus(String propostaId) {
        List<Variable> matches = camundaClient.newVariableSearchRequest()
                .filter(f -> f.name("propostaId").value("\"" + propostaId + "\""))
                .send()
                .join()
                .items();

        if (matches.isEmpty()) {
            return new PropostaStatusResponse(propostaId, null, "AGUARDANDO_INDEXACAO", null, null, null, null);
        }

        Long processInstanceKey = matches.getFirst().getProcessInstanceKey();
        ProcessInstance instance = camundaClient.newProcessInstanceGetRequest(processInstanceKey)
                .send()
                .join();

        Map<String, String> vars = buscarVariaveisDaInstancia(processInstanceKey);
        List<UserTask> openTasks = camundaClient.newUserTaskSearchRequest()
                .filter(f -> f.processInstanceKey(processInstanceKey).state(UserTaskState.CREATED))
                .send()
                .join()
                .items();

        Long userTaskKey = openTasks.isEmpty() ? null : openTasks.getFirst().getUserTaskKey();
        Boolean antifraudeOk = vars.containsKey("antifraudeOk")
                ? Boolean.parseBoolean(vars.get("antifraudeOk"))
                : null;

        return new PropostaStatusResponse(
                propostaId,
                processInstanceKey,
                instance.getState().name(),
                vars.get("numeroConta"),
                vars.get("statusFinal"),
                antifraudeOk,
                userTaskKey
        );
    }

    public List<TarefaManualResponse> listarTarefasManuais() {
        List<UserTask> tasks = camundaClient.newUserTaskSearchRequest()
                .filter(f -> f.bpmnProcessId("abertura-conta-bancaria").state(UserTaskState.CREATED))
                .send()
                .join()
                .items();

        return tasks.stream()
                .map(task -> {
                    Map<String, String> vars = buscarVariaveisDaInstancia(task.getProcessInstanceKey());
                    return new TarefaManualResponse(
                            task.getUserTaskKey(),
                            task.getProcessInstanceKey(),
                            vars.get("propostaId"),
                            vars.get("nomeCliente"),
                            vars.get("cpf"),
                            vars.get("rendaMensal")
                    );
                })
                .toList();
    }

    public void aprovarTarefaManual(long userTaskKey) {
        camundaClient.newCompleteUserTaskCommand(userTaskKey)
                .variables(Map.of("aprovadoManual", true))
                .send()
                .join();
    }

    public void negarTarefaManual(long userTaskKey) {
        camundaClient.newCompleteUserTaskCommand(userTaskKey)
                .variables(Map.of("aprovadoManual", false, "statusFinal", "CONTA_NEGADA"))
                .send()
                .join();
    }

    private Map<String, String> buscarVariaveisDaInstancia(Long processInstanceKey) {
        List<Variable> variables = camundaClient.newVariableSearchRequest()
                .filter(f -> f.processInstanceKey(processInstanceKey))
                .send()
                .join()
                .items();

        Map<String, String> result = new HashMap<>();
        for (Variable variable : variables) {
            result.put(variable.getName(), unquote(variable.getValue()));
        }
        return result;
    }

    private String unquote(String raw) {
        if (raw != null && raw.length() >= 2 && raw.startsWith("\"") && raw.endsWith("\"")) {
            return raw.substring(1, raw.length() - 1);
        }
        return raw;
    }
}
