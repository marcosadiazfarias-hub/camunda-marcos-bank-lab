package br.com.itau.conta.adapter.out.zeebe;

import br.com.itau.conta.adapter.in.web.PropostaStatusResponse;
import br.com.itau.conta.adapter.in.web.TarefaManualResponse;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.CamundaFuture;
import io.camunda.client.api.command.CompleteUserTaskCommandStep1;
import io.camunda.client.api.fetch.ProcessInstanceGetRequest;
import io.camunda.client.api.response.CompleteUserTaskResponse;
import io.camunda.client.api.search.enums.ProcessInstanceState;
import io.camunda.client.api.search.filter.UserTaskFilter;
import io.camunda.client.api.search.filter.VariableFilter;
import io.camunda.client.api.search.request.UserTaskSearchRequest;
import io.camunda.client.api.search.request.VariableSearchRequest;
import io.camunda.client.api.search.response.ProcessInstance;
import io.camunda.client.api.search.response.SearchResponse;
import io.camunda.client.api.search.response.UserTask;
import io.camunda.client.api.search.response.Variable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CamundaProcessoAdapterTest {

    @Mock
    private CamundaClient camundaClient;

    private CamundaProcessoAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new CamundaProcessoAdapter(camundaClient);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnAguardandoIndexacaoWhenNoVariablesMatch() {
        VariableSearchRequest varRequest = mock(VariableSearchRequest.class);
        CamundaFuture<SearchResponse<Variable>> future = mock(CamundaFuture.class);
        SearchResponse<Variable> response = mock(SearchResponse.class);

        when(camundaClient.newVariableSearchRequest()).thenReturn(varRequest);
        when(varRequest.filter(any(Consumer.class))).thenAnswer(inv -> {
            Consumer<VariableFilter> consumer = inv.getArgument(0);
            VariableFilter filter = mock(VariableFilter.class);
            when(filter.name("propostaId")).thenReturn(filter);
            consumer.accept(filter);
            return varRequest;
        });
        when(varRequest.send()).thenReturn(future);
        when(future.join()).thenReturn(response);
        when(response.items()).thenReturn(List.of());

        PropostaStatusResponse status = adapter.consultarStatus("PROP-999");

        assertThat(status.state()).isEqualTo("AGUARDANDO_INDEXACAO");
        assertThat(status.processInstanceKey()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnCompletedStatusWithAccountAndVariables() {
        VariableSearchRequest varSearchId = mock(VariableSearchRequest.class);
        VariableSearchRequest varSearchAll = mock(VariableSearchRequest.class);
        CamundaFuture<SearchResponse<Variable>> futureId = mock(CamundaFuture.class);
        CamundaFuture<SearchResponse<Variable>> futureAll = mock(CamundaFuture.class);
        SearchResponse<Variable> respId = mock(SearchResponse.class);
        SearchResponse<Variable> respAll = mock(SearchResponse.class);

        Variable matchVar = mockVar("propostaId", "\"PROP-1\"", 42L);
        Variable varConta = mockVar("numeroConta", "\"341-AABB1122\"", 42L);
        Variable varStatus = mockVar("statusFinal", "\"CONTA_ABERTA\"", 42L);
        Variable varAntifraude = mockVar("antifraudeOk", "true", 42L);
        Variable varShort = mockVar("shortFlag", "\"", 42L);
        Variable varNull = mockVar("nullVar", null, 42L);

        when(camundaClient.newVariableSearchRequest()).thenReturn(varSearchId, varSearchAll);
        when(varSearchId.filter(any(Consumer.class))).thenReturn(varSearchId);
        when(varSearchId.send()).thenReturn(futureId);
        when(futureId.join()).thenReturn(respId);
        when(respId.items()).thenReturn(List.of(matchVar));

        ProcessInstanceGetRequest piReq = mock(ProcessInstanceGetRequest.class);
        CamundaFuture<ProcessInstance> piFuture = mock(CamundaFuture.class);
        ProcessInstance pi = mock(ProcessInstance.class);
        when(camundaClient.newProcessInstanceGetRequest(42L)).thenReturn(piReq);
        when(piReq.send()).thenReturn(piFuture);
        when(piFuture.join()).thenReturn(pi);
        when(pi.getState()).thenReturn(ProcessInstanceState.COMPLETED);

        when(varSearchAll.filter(any(Consumer.class))).thenAnswer(inv -> {
            Consumer<VariableFilter> consumer = inv.getArgument(0);
            consumer.accept(mock(VariableFilter.class));
            return varSearchAll;
        });
        when(varSearchAll.send()).thenReturn(futureAll);
        when(futureAll.join()).thenReturn(respAll);
        Variable varUnclosedQuote = mockVar("unclosed", "\"abc", 42L);
        Variable duplicateVar = mockVar("numeroConta", "\"341-AABB1122\"", 42L);
        when(respAll.items()).thenReturn(List.of(matchVar, varConta, varStatus, varAntifraude, varShort, varNull, varUnclosedQuote, duplicateVar));

        UserTaskSearchRequest taskReq = mock(UserTaskSearchRequest.class);
        CamundaFuture<SearchResponse<UserTask>> taskFuture = mock(CamundaFuture.class);
        SearchResponse<UserTask> taskResp = mock(SearchResponse.class);
        when(camundaClient.newUserTaskSearchRequest()).thenReturn(taskReq);
        when(taskReq.filter(any(Consumer.class))).thenAnswer(inv -> {
            Consumer<UserTaskFilter> consumer = inv.getArgument(0);
            UserTaskFilter filter = mock(UserTaskFilter.class);
            when(filter.processInstanceKey(42L)).thenReturn(filter);
            consumer.accept(filter);
            return taskReq;
        });
        when(taskReq.send()).thenReturn(taskFuture);
        when(taskFuture.join()).thenReturn(taskResp);
        when(taskResp.items()).thenReturn(List.of());

        PropostaStatusResponse status = adapter.consultarStatus("PROP-1");

        assertThat(status.state()).isEqualTo("COMPLETED");
        assertThat(status.numeroConta()).isEqualTo("341-AABB1122");
        assertThat(status.statusFinal()).isEqualTo("CONTA_ABERTA");
        assertThat(status.antifraudeOk()).isTrue();
        assertThat(status.userTaskKey()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnActiveStatusWithPendingUserTaskAndNullAntifraude() {
        VariableSearchRequest varSearchId = mock(VariableSearchRequest.class);
        VariableSearchRequest varSearchAll = mock(VariableSearchRequest.class);
        CamundaFuture<SearchResponse<Variable>> futureId = mock(CamundaFuture.class);
        CamundaFuture<SearchResponse<Variable>> futureAll = mock(CamundaFuture.class);
        SearchResponse<Variable> respId = mock(SearchResponse.class);
        SearchResponse<Variable> respAll = mock(SearchResponse.class);

        Variable matchVar = mockVar("propostaId", "\"PROP-2\"", 77L);
        when(camundaClient.newVariableSearchRequest()).thenReturn(varSearchId, varSearchAll);
        when(varSearchId.filter(any(Consumer.class))).thenReturn(varSearchId);
        when(varSearchId.send()).thenReturn(futureId);
        when(futureId.join()).thenReturn(respId);
        when(respId.items()).thenReturn(List.of(matchVar));

        ProcessInstanceGetRequest piReq = mock(ProcessInstanceGetRequest.class);
        CamundaFuture<ProcessInstance> piFuture = mock(CamundaFuture.class);
        ProcessInstance pi = mock(ProcessInstance.class);
        when(camundaClient.newProcessInstanceGetRequest(77L)).thenReturn(piReq);
        when(piReq.send()).thenReturn(piFuture);
        when(piFuture.join()).thenReturn(pi);
        when(pi.getState()).thenReturn(ProcessInstanceState.ACTIVE);

        when(varSearchAll.filter(any(Consumer.class))).thenReturn(varSearchAll);
        when(varSearchAll.send()).thenReturn(futureAll);
        when(futureAll.join()).thenReturn(respAll);
        when(respAll.items()).thenReturn(List.of(matchVar));

        UserTask task = mock(UserTask.class);
        when(task.getUserTaskKey()).thenReturn(888L);
        UserTaskSearchRequest taskReq = mock(UserTaskSearchRequest.class);
        CamundaFuture<SearchResponse<UserTask>> taskFuture = mock(CamundaFuture.class);
        SearchResponse<UserTask> taskResp = mock(SearchResponse.class);
        when(camundaClient.newUserTaskSearchRequest()).thenReturn(taskReq);
        when(taskReq.filter(any(Consumer.class))).thenReturn(taskReq);
        when(taskReq.send()).thenReturn(taskFuture);
        when(taskFuture.join()).thenReturn(taskResp);
        when(taskResp.items()).thenReturn(List.of(task));

        PropostaStatusResponse status = adapter.consultarStatus("PROP-2");

        assertThat(status.state()).isEqualTo("ACTIVE");
        assertThat(status.antifraudeOk()).isNull();
        assertThat(status.userTaskKey()).isEqualTo(888L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldListManualTasksAndCompleteTask() {
        UserTask task = mock(UserTask.class);
        when(task.getUserTaskKey()).thenReturn(500L);
        when(task.getProcessInstanceKey()).thenReturn(77L);

        UserTaskSearchRequest taskReq = mock(UserTaskSearchRequest.class);
        CamundaFuture<SearchResponse<UserTask>> taskFuture = mock(CamundaFuture.class);
        SearchResponse<UserTask> taskResp = mock(SearchResponse.class);
        when(camundaClient.newUserTaskSearchRequest()).thenReturn(taskReq);
        when(taskReq.filter(any(Consumer.class))).thenAnswer(inv -> {
            Consumer<UserTaskFilter> consumer = inv.getArgument(0);
            UserTaskFilter filter = mock(UserTaskFilter.class);
            when(filter.bpmnProcessId("abertura-conta-bancaria")).thenReturn(filter);
            consumer.accept(filter);
            return taskReq;
        });
        when(taskReq.send()).thenReturn(taskFuture);
        when(taskFuture.join()).thenReturn(taskResp);
        when(taskResp.items()).thenReturn(List.of(task));

        VariableSearchRequest varSearchAll = mock(VariableSearchRequest.class);
        CamundaFuture<SearchResponse<Variable>> futureAll = mock(CamundaFuture.class);
        SearchResponse<Variable> respAll = mock(SearchResponse.class);
        when(camundaClient.newVariableSearchRequest()).thenReturn(varSearchAll);
        when(varSearchAll.filter(any(Consumer.class))).thenReturn(varSearchAll);
        when(varSearchAll.send()).thenReturn(futureAll);
        when(futureAll.join()).thenReturn(respAll);
        List<Variable> taskVars = List.of(
                mockVar("propostaId", "\"PROP-2\"", 77L),
                mockVar("nomeCliente", "\"Carlos\"", 77L),
                mockVar("cpf", "\"98765432100\"", 77L),
                mockVar("rendaMensal", "3200", 77L)
        );
        when(respAll.items()).thenReturn(taskVars);

        List<TarefaManualResponse> tarefas = adapter.listarTarefasManuais();

        assertThat(tarefas).containsExactly(
                new TarefaManualResponse(500L, 77L, "PROP-2", "Carlos", "98765432100", "3200")
        );

        CompleteUserTaskCommandStep1 completeStep = mock(CompleteUserTaskCommandStep1.class);
        CamundaFuture<CompleteUserTaskResponse> completeFuture = mock(CamundaFuture.class);
        when(camundaClient.newCompleteUserTaskCommand(500L)).thenReturn(completeStep);
        when(completeStep.variables(Map.of("aprovadoManual", true))).thenReturn(completeStep);
        when(completeStep.send()).thenReturn(completeFuture);

        adapter.aprovarTarefaManual(500L);

        verify(completeStep).send();
        verify(completeFuture).join();

        CompleteUserTaskCommandStep1 denyStep = mock(CompleteUserTaskCommandStep1.class);
        CamundaFuture<CompleteUserTaskResponse> denyFuture = mock(CamundaFuture.class);
        when(camundaClient.newCompleteUserTaskCommand(501L)).thenReturn(denyStep);
        when(denyStep.variables(Map.of("aprovadoManual", false, "statusFinal", "CONTA_NEGADA"))).thenReturn(denyStep);
        when(denyStep.send()).thenReturn(denyFuture);

        adapter.negarTarefaManual(501L);

        verify(denyStep).send();
        verify(denyFuture).join();
    }

    private Variable mockVar(String name, String value, Long processInstanceKey) {
        Variable v = mock(Variable.class);
        when(v.getName()).thenReturn(name);
        when(v.getValue()).thenReturn(value);
        if (processInstanceKey != null) {
            org.mockito.Mockito.lenient().when(v.getProcessInstanceKey()).thenReturn(processInstanceKey);
        }
        return v;
    }
}
