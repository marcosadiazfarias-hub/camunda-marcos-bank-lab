package br.com.itau.conta.adapter.in.web;

public record TarefaManualResponse(
        Long userTaskKey,
        Long processInstanceKey,
        String propostaId,
        String nomeCliente,
        String cpf,
        String rendaMensal
) {}
