package br.com.itau.conta.domain.usecase;

import br.com.itau.conta.domain.exception.FraudeDetectadaException;
import br.com.itau.conta.domain.model.PropostaConta;
import org.springframework.stereotype.Service;

@Service
public class ValidarFraudeUseCase {

    public void validar(PropostaConta proposta) {
        if (proposta.cpf() != null && proposta.cpf().startsWith("000")) {
            throw new FraudeDetectadaException("CPF bloqueado na política antifraude: " + proposta.cpf());
        }
    }
}