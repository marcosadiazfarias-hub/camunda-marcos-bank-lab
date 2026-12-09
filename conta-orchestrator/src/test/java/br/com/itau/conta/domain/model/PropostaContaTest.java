package br.com.itau.conta.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PropostaContaTest {

    @Test
    void shouldCreateAndComparePropostaContaRecord() {
        BigDecimal renda = new BigDecimal("7500.50");
        PropostaConta proposta1 = new PropostaConta("prop-1", "12345678901", "Maria Silva", renda);
        PropostaConta proposta2 = new PropostaConta("prop-1", "12345678901", "Maria Silva", new BigDecimal("7500.50"));

        assertThat(proposta1.propostaId()).isEqualTo("prop-1");
        assertThat(proposta1.cpf()).isEqualTo("12345678901");
        assertThat(proposta1.nomeCliente()).isEqualTo("Maria Silva");
        assertThat(proposta1.rendaMensal()).isEqualByComparingTo("7500.50");
        assertThat(proposta1).isEqualTo(proposta2);
        assertThat(proposta1.hashCode()).isEqualTo(proposta2.hashCode());
        assertThat(proposta1.toString()).contains("prop-1", "12345678901", "Maria Silva", "7500.50");
    }

    @Test
    void shouldAllowNullFieldsInRecord() {
        PropostaConta proposta = new PropostaConta(null, null, null, null);

        assertThat(proposta.propostaId()).isNull();
        assertThat(proposta.cpf()).isNull();
        assertThat(proposta.nomeCliente()).isNull();
        assertThat(proposta.rendaMensal()).isNull();
    }
}
