package br.com.itau.conta.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditoriaEventoRepository extends JpaRepository<AuditoriaEventoEntity, Long> {

    List<AuditoriaEventoEntity> findByPropostaIdOrderByOcorridoEmDesc(String propostaId);

    List<AuditoriaEventoEntity> findTop50ByOrderByOcorridoEmDesc();
}
