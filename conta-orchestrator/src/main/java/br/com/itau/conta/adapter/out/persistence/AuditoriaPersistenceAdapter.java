package br.com.itau.conta.adapter.out.persistence;

import br.com.itau.conta.adapter.in.web.CorrelationIdFilter;
import br.com.itau.conta.domain.model.PropostaConta;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Component
public class AuditoriaPersistenceAdapter {

    private static final BigDecimal LIMITE_RENDA_AUTOMATICA = new BigDecimal("5000");

    private final PropostaHistoricoRepository historicoRepository;
    private final AuditoriaEventoRepository auditoriaRepository;

    public AuditoriaPersistenceAdapter(
            PropostaHistoricoRepository historicoRepository,
            AuditoriaEventoRepository auditoriaRepository) {
        this.historicoRepository = historicoRepository;
        this.auditoriaRepository = auditoriaRepository;
    }

    @Transactional
    public void registrarRecebimento(PropostaConta proposta) {
        OffsetDateTime agora = OffsetDateTime.now();
        String id = safeId(proposta.propostaId());
        historicoRepository.save(new PropostaHistoricoEntity(
                id,
                mascararCpf(proposta.cpf()),
                safeText(proposta.nomeCliente(), 180),
                proposta.rendaMensal() != null ? proposta.rendaMensal() : BigDecimal.ZERO,
                "RECEBIDA",
                agora
        ));
        registrarEvento(id, "PROPOSTA_RECEBIDA", "Proposta enviada ao Camunda");
    }

    @Transactional
    public void registrarErroPublicacao(PropostaConta proposta, String motivo) {
        String id = safeId(proposta.propostaId());
        atualizarHistoricoSeExistir(id, "ERRO_PUBLICACAO", null);
        registrarEvento(id, "ERRO_PUBLICACAO", safeText(motivo, 500));
    }

    @Transactional
    public void registrarAntifraudeAprovado(String propostaId, BigDecimal rendaMensal) {
        String status = rendaMensal.compareTo(LIMITE_RENDA_AUTOMATICA) >= 0
                ? "APROVADA_AUTOMATICA"
                : "AGUARDANDO_MESA";
        atualizarHistoricoSeExistir(propostaId, status, null);
        registrarEvento(propostaId, "ANTIFRAUDE_APROVADO", "Renda avaliada: " + rendaMensal);
    }

    @Transactional
    public void registrarFraudeDetectada(String propostaId, String motivo) {
        atualizarHistoricoSeExistir(propostaId, "FRAUDE", null);
        registrarEvento(propostaId, "FRAUDE_DETECTADA", safeText(motivo, 500));
    }

    @Transactional
    public void registrarDecisaoManual(String propostaId, long userTaskKey, boolean aprovado) {
        String status = aprovado ? "APROVADA_MESA" : "NEGADA_MESA";
        String evento = aprovado ? "TAREFA_MANUAL_APROVADA" : "TAREFA_MANUAL_NEGADA";
        if (propostaId != null && !propostaId.isBlank()) {
            atualizarHistoricoSeExistir(propostaId, status, null);
        }
        registrarEvento(
                propostaId != null && !propostaId.isBlank() ? propostaId : "TASK-" + userTaskKey,
                evento,
                "Decisao na task #" + userTaskKey
        );
    }

    @Transactional
    public void registrarContaEfetivada(String propostaId, String numeroConta) {
        atualizarHistoricoSeExistir(propostaId, "CONTA_ABERTA", numeroConta);
        registrarEvento(propostaId, "CONTA_EFETIVADA", "Conta aberta: " + numeroConta);
    }

    @Transactional(readOnly = true)
    public List<PropostaHistoricoEntity> listarHistorico() {
        return historicoRepository.findAllByOrderByAtualizadoEmDesc();
    }

    @Transactional(readOnly = true)
    public List<AuditoriaEventoEntity> listarAuditoria(String propostaId) {
        if (propostaId != null && !propostaId.isBlank()) {
            return auditoriaRepository.findByPropostaIdOrderByOcorridoEmDesc(propostaId.trim());
        }
        return auditoriaRepository.findTop50ByOrderByOcorridoEmDesc();
    }

    private void atualizarHistoricoSeExistir(String propostaId, String status, String numeroConta) {
        historicoRepository.findById(propostaId).ifPresent(entity -> {
            entity.atualizarStatus(status, numeroConta, OffsetDateTime.now());
            historicoRepository.save(entity);
        });
    }

    private void registrarEvento(String propostaId, String evento, String detalhe) {
        auditoriaRepository.save(new AuditoriaEventoEntity(
                safeId(propostaId),
                evento,
                safeText(detalhe, 500),
                MDC.get(CorrelationIdFilter.MDC_KEY),
                OffsetDateTime.now()
        ));
    }

    private String mascararCpf(String cpf) {
        if (cpf == null) {
            return "000.***.***-00";
        }
        String digits = cpf.replaceAll("\\D", "");
        if (digits.length() < 11) {
            return "***.***.***-**";
        }
        return digits.substring(0, 3) + ".***.***-" + digits.substring(9, 11);
    }

    private String safeId(String id) {
        return safeText(id != null ? id : "DESCONHECIDO", 120);
    }

    private String safeText(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen);
    }
}
