package br.com.itau.conta.domain.usecase;

import br.com.itau.conta.domain.model.PropostaConta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class EfetivarContaUseCase {

    private static final Logger log = LoggerFactory.getLogger(EfetivarContaUseCase.class);

    public String efetivar(PropostaConta proposta) {
        String numeroConta = "341-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        log.info("Conta {} efetivada com sucesso para proposta {} (Cliente: {})",
                numeroConta, proposta.propostaId(), proposta.nomeCliente());
        return numeroConta;
    }
}