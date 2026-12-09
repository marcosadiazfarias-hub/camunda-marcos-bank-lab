package br.com.itau.conta.domain.exception;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FraudeDetectadaExceptionTest {

    @Test
    void shouldStoreMessageAndExtendRuntimeException() {
        FraudeDetectadaException exception = new FraudeDetectadaException("Fraude identificada para o CPF");

        assertThat(exception)
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Fraude identificada para o CPF");
    }
}
