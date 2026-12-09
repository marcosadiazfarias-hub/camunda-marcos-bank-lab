package br.com.itau.conta.adapter.out.persistence;

import br.com.itau.conta.adapter.in.web.CorrelationIdFilter;
import br.com.itau.conta.domain.model.PropostaConta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditoriaPersistenceAdapterTest {

    @Mock
    private PropostaHistoricoRepository historicoRepository;

    @Mock
    private AuditoriaEventoRepository auditoriaRepository;

    private AuditoriaPersistenceAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new AuditoriaPersistenceAdapter(historicoRepository, auditoriaRepository);
        MDC.put(CorrelationIdFilter.MDC_KEY, "corr-test-1");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void shouldPersistRecebimentoAndHandleNullOrShortFields() {
        PropostaConta proposta = new PropostaConta("PROP-1", "12345678901", "Ana Silva", new BigDecimal("8500"));
        adapter.registrarRecebimento(proposta);

        ArgumentCaptor<PropostaHistoricoEntity> captor = ArgumentCaptor.forClass(PropostaHistoricoEntity.class);
        verify(historicoRepository).save(captor.capture());

        PropostaHistoricoEntity saved = captor.getValue();
        assertThat(saved.getPropostaId()).isEqualTo("PROP-1");
        assertThat(saved.getCpfMascarado()).isEqualTo("123.***.***-01");
        assertThat(saved.getNomeCliente()).isEqualTo("Ana Silva");
        assertThat(saved.getRendaMensal()).isEqualByComparingTo("8500");
        assertThat(saved.getStatus()).isEqualTo("RECEBIDA");
        assertThat(saved.getCriadoEm()).isNotNull();
        assertThat(saved.getAtualizadoEm()).isNotNull();

        PropostaConta nullFields = new PropostaConta(null, null, null, null);
        adapter.registrarRecebimento(nullFields);

        PropostaConta shortCpfLongId = new PropostaConta("A".repeat(150), "123", "Nome", BigDecimal.TEN);
        adapter.registrarRecebimento(shortCpfLongId);
    }

    @Test
    void shouldUpdateHistoricoAndRecordAuditEventsAcrossAllTransitions() {
        PropostaHistoricoEntity existing = new PropostaHistoricoEntity(
                "PROP-2", "123.***.***-01", "Carlos", new BigDecimal("3200"), "RECEBIDA", OffsetDateTime.now());
        when(historicoRepository.findById("PROP-2")).thenReturn(Optional.of(existing));
        when(historicoRepository.findById("PROP-MISSING")).thenReturn(Optional.empty());

        adapter.registrarErroPublicacao(new PropostaConta("PROP-2", "12345678901", "Carlos", BigDecimal.TEN), "Erro");
        assertThat(existing.getStatus()).isEqualTo("ERRO_PUBLICACAO");

        adapter.registrarAntifraudeAprovado("PROP-2", new BigDecimal("5000"));
        assertThat(existing.getStatus()).isEqualTo("APROVADA_AUTOMATICA");

        adapter.registrarAntifraudeAprovado("PROP-2", new BigDecimal("3200"));
        assertThat(existing.getStatus()).isEqualTo("AGUARDANDO_MESA");

        adapter.registrarFraudeDetectada("PROP-2", "CPF bloqueado");
        assertThat(existing.getStatus()).isEqualTo("FRAUDE");

        adapter.registrarDecisaoManual("PROP-2", 90L, true);
        assertThat(existing.getStatus()).isEqualTo("APROVADA_MESA");

        adapter.registrarDecisaoManual("PROP-2", 91L, false);
        assertThat(existing.getStatus()).isEqualTo("NEGADA_MESA");

        adapter.registrarDecisaoManual(null, 92L, true);
        adapter.registrarDecisaoManual("  ", 93L, false);

        adapter.registrarContaEfetivada("PROP-2", "341-ABCD1234");
        assertThat(existing.getStatus()).isEqualTo("CONTA_ABERTA");
        assertThat(existing.getNumeroConta()).isEqualTo("341-ABCD1234");

        adapter.registrarContaEfetivada("PROP-MISSING", "341-00000000");

        ArgumentCaptor<AuditoriaEventoEntity> eventCaptor = ArgumentCaptor.forClass(AuditoriaEventoEntity.class);
        verify(auditoriaRepository, org.mockito.Mockito.times(10)).save(eventCaptor.capture());
        AuditoriaEventoEntity lastEvent = eventCaptor.getValue();
        assertThat(lastEvent.getId()).isNull();
        assertThat(lastEvent.getPropostaId()).isEqualTo("PROP-MISSING");
        assertThat(lastEvent.getEvento()).isEqualTo("CONTA_EFETIVADA");
        assertThat(lastEvent.getDetalhe()).contains("341-00000000");
        assertThat(lastEvent.getCorrelationId()).isEqualTo("corr-test-1");
        assertThat(lastEvent.getOcorridoEm()).isNotNull();
    }

    @Test
    void shouldListHistoricoAndAuditoriaWithAndWithoutFilter() {
        PropostaHistoricoEntity hist = new PropostaHistoricoEntity();
        AuditoriaEventoEntity ev = new AuditoriaEventoEntity();
        when(historicoRepository.findAllByOrderByAtualizadoEmDesc()).thenReturn(List.of(hist));
        when(auditoriaRepository.findByPropostaIdOrderByOcorridoEmDesc("PROP-1")).thenReturn(List.of(ev));
        when(auditoriaRepository.findTop50ByOrderByOcorridoEmDesc()).thenReturn(List.of(ev));

        assertThat(adapter.listarHistorico()).containsExactly(hist);
        assertThat(adapter.listarAuditoria(" PROP-1 ")).containsExactly(ev);
        assertThat(adapter.listarAuditoria(null)).containsExactly(ev);
        assertThat(adapter.listarAuditoria("   ")).containsExactly(ev);
    }
}
