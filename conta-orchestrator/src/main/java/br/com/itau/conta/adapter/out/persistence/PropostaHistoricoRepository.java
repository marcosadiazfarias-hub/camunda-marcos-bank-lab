package br.com.itau.conta.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PropostaHistoricoRepository extends JpaRepository<PropostaHistoricoEntity, String> {

    List<PropostaHistoricoEntity> findAllByOrderByAtualizadoEmDesc();
}
