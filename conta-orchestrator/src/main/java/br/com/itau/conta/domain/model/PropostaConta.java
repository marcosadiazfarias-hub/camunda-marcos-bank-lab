package br.com.itau.conta.domain.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PropostaConta(
        @NotBlank(message = "propostaId obrigatorio")
        @Pattern(regexp = "^[A-Za-z0-9_-]{3,64}$", message = "propostaId deve conter apenas letras, numeros, '-' ou '_' (3 a 64 caracteres)")
        String propostaId,

        @NotBlank(message = "cpf obrigatorio")
        @Pattern(regexp = "^\\d{11}$", message = "cpf deve conter exatamente 11 digitos numericos")
        String cpf,

        @NotBlank(message = "nomeCliente obrigatorio")
        @Size(min = 3, max = 180, message = "nomeCliente deve ter entre 3 e 180 caracteres")
        @Pattern(regexp = "^[\\p{L}0-9 .'-]+$", message = "nomeCliente contem caracteres invalidos")
        String nomeCliente,

        @NotNull(message = "rendaMensal obrigatoria")
        @DecimalMin(value = "0.01", message = "rendaMensal deve ser maior que zero")
        @DecimalMax(value = "100000000.00", message = "rendaMensal excede o limite permitido")
        BigDecimal rendaMensal
) {}
