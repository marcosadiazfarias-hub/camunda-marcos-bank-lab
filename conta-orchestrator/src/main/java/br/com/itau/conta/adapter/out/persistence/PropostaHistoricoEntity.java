package br.com.itau.conta.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "propostas_historico")
public class PropostaHistoricoEntity {

    @Id
    @Column(name = "proposta_id", nullable = false, length = 120)
    private String propostaId;

    @Column(name = "cpf_mascarado", nullable = false, length = 20)
    private String cpfMascarado;

    @Column(name = "nome_cliente", nullable = false, length = 180)
    private String nomeCliente;

    @Column(name = "renda_mensal", nullable = false, precision = 15, scale = 2)
    private BigDecimal rendaMensal;

    @Column(name = "status", nullable = false, length = 40)
    private String status;

    @Column(name = "numero_conta", length = 30)
    private String numeroConta;

    @Column(name = "criado_em", nullable = false)
    private OffsetDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private OffsetDateTime atualizadoEm;

    protected PropostaHistoricoEntity() {
    }

    public PropostaHistoricoEntity(
            String propostaId,
            String cpfMascarado,
            String nomeCliente,
            BigDecimal rendaMensal,
            String status,
            OffsetDateTime agora) {
        this.propostaId = propostaId;
        this.cpfMascarado = cpfMascarado;
        this.nomeCliente = nomeCliente;
        this.rendaMensal = rendaMensal;
        this.status = status;
        this.criadoEm = agora;
        this.atualizadoEm = agora;
    }

    public void atualizarStatus(String novoStatus, String numeroConta, OffsetDateTime agora) {
        this.status = novoStatus;
        if (numeroConta != null) {
            this.numeroConta = numeroConta;
        }
        this.atualizadoEm = agora;
    }

    public String getPropostaId() {
        return propostaId;
    }

    public String getCpfMascarado() {
        return cpfMascarado;
    }

    public String getNomeCliente() {
        return nomeCliente;
    }

    public BigDecimal getRendaMensal() {
        return rendaMensal;
    }

    public String getStatus() {
        return status;
    }

    public String getNumeroConta() {
        return numeroConta;
    }

    public OffsetDateTime getCriadoEm() {
        return criadoEm;
    }

    public OffsetDateTime getAtualizadoEm() {
        return atualizadoEm;
    }
}
