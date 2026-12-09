package br.com.itau.conta.adapter.in.web;

import io.camunda.client.api.ProblemDetail;
import io.camunda.client.api.command.ProblemException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void shouldHandleCamundaConflictAndBadGateway() {
        ProblemDetail conflictDetail = mock(ProblemDetail.class);
        when(conflictDetail.getStatus()).thenReturn(409);
        ProblemException conflictEx = mock(ProblemException.class);
        when(conflictEx.details()).thenReturn(conflictDetail);

        ResponseEntity<Map<String, String>> conflictResp = handler.handleCamundaProblem(conflictEx);
        assertThat(conflictResp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        ProblemException nullDetailEx = mock(ProblemException.class);
        when(nullDetailEx.details()).thenReturn(null);
        ResponseEntity<Map<String, String>> gatewayResp = handler.handleCamundaProblem(nullDetailEx);
        assertThat(gatewayResp.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);

        ProblemDetail otherDetail = mock(ProblemDetail.class);
        when(otherDetail.getStatus()).thenReturn(503);
        ProblemException otherEx = mock(ProblemException.class);
        when(otherEx.details()).thenReturn(otherDetail);
        assertThat(handler.handleCamundaProblem(otherEx).getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void shouldHandleBadRequestAndGenericExceptionsWithoutLeakingDetails() {
        ResponseEntity<Map<String, String>> badReq = handler.handleBadRequest();
        assertThat(badReq.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badReq.getBody()).containsEntry("erro", "Requisicao invalida");

        ResponseEntity<Map<String, String>> generic = handler.handleGeneric();
        assertThat(generic.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(generic.getBody()).containsEntry("erro", "Erro interno ao processar solicitacao");
    }
}
