package br.com.itau.conta.domain.model;

import java.math.BigDecimal;

public record PropostaConta(
        String propostaId,
        String cpf,
        String nomeCliente,
        BigDecimal rendaMensal
) {}