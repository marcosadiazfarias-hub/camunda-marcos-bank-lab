package br.com.itau.conta.adapter.in.web;

public record PropostaStatusResponse(
        String propostaId,
        Long processInstanceKey,
        String state,
        String numeroConta,
        String statusFinal,
        Boolean antifraudeOk,
        Long userTaskKey
) {}
