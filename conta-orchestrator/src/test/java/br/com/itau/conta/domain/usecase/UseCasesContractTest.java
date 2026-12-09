package br.com.itau.conta.domain.usecase;

import br.com.itau.conta.domain.exception.FraudeDetectadaException;
import br.com.itau.conta.domain.model.PropostaConta;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UseCasesContractTest {

    @Test
    void shouldEfetivarContaAndReturnFormattedAccountNumber() {
        EfetivarContaUseCase useCase = new EfetivarContaUseCase();
        PropostaConta proposta = new PropostaConta("id-1", "11122233344", "Joao Souza", new BigDecimal("5000.00"));

        String numeroConta = useCase.efetivar(proposta);

        assertThat(numeroConta).matches("341-[A-F0-9]{8}");
    }

    @Test
    void shouldPassValidarFraudeWhenCpfIsValidOrNull() {
        ValidarFraudeUseCase useCase = new ValidarFraudeUseCase();

        assertThatCode(() -> useCase.validar(
                new PropostaConta("id-2", "55566677788", "Ana Lima", BigDecimal.TEN)))
                .doesNotThrowAnyException();

        assertThatCode(() -> useCase.validar(
                new PropostaConta("id-3", null, "Ana Lima", BigDecimal.TEN)))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldThrowFraudeDetectadaExceptionWhenCpfStartsWith000() {
        ValidarFraudeUseCase useCase = new ValidarFraudeUseCase();
        PropostaConta proposta = new PropostaConta("id-4", "00012345678", "Fraude Teste", BigDecimal.ONE);

        assertThatThrownBy(() -> useCase.validar(proposta))
                .isInstanceOf(FraudeDetectadaException.class)
                .hasMessageContaining("00012345678");
    }
}
