package br.com.itau.conta.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

@Entity
@Table(name = "auditoria_eventos")
public class AuditoriaEventoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "proposta_id", nullable = false, length = 120)
    private String propostaId;

    @Column(name = "evento", nullable = false, length = 50)
    private String evento;

    @Column(name = "detalhe", nullable = false, length = 500)
    private String detalhe;

    @Column(name = "correlation_id", length = 80)
    private String correlationId;

    @Column(name = "ocorrido_em", nullable = false)
    private OffsetDateTime ocorridoEm;

    protected AuditoriaEventoEntity() {
    }

    public AuditoriaEventoEntity(
            String propostaId,
            String evento,
            String detalhe,
            String correlationId,
            OffsetDateTime ocorridoEm) {
        this.propostaId = propostaId;
        this.evento = evento;
        this.detalhe = detalhe;
        this.correlationId = correlationId;
        this.ocorridoEm = ocorridoEm;
    }

    public Long getId() {
        return id;
    }

    public String getPropostaId() {
        return propostaId;
    }

    public String getEvento() {
        return evento;
    }

    public String getDetalhe() {
        return detalhe;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public OffsetDateTime getOcorridoEm() {
        return ocorridoEm;
    }
}
