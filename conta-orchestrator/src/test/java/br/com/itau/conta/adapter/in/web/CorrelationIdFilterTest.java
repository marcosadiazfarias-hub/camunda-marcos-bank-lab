package br.com.itau.conta.adapter.in.web;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void shouldUseIncomingCorrelationIdAndClearMdcAfterRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdFilter.HEADER, "req-corr-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcInsideChain = new AtomicReference<>();

        FilterChain chain = (req, res) -> mdcInsideChain.set(MDC.get(CorrelationIdFilter.MDC_KEY));

        filter.doFilterInternal(request, response, chain);

        assertThat(mdcInsideChain.get()).isEqualTo("req-corr-123");
        assertThat(response.getHeader(CorrelationIdFilter.HEADER)).isEqualTo("req-corr-123");
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void shouldGenerateCorrelationIdWhenHeaderIsMissingOrBlank() throws Exception {
        MockHttpServletRequest missingHeaderReq = new MockHttpServletRequest();
        MockHttpServletResponse missingHeaderRes = new MockHttpServletResponse();
        filter.doFilterInternal(missingHeaderReq, missingHeaderRes, (req, res) -> {});
        assertThat(missingHeaderRes.getHeader(CorrelationIdFilter.HEADER)).isNotBlank();

        MockHttpServletRequest blankHeaderReq = new MockHttpServletRequest();
        blankHeaderReq.addHeader(CorrelationIdFilter.HEADER, "   ");
        MockHttpServletResponse blankHeaderRes = new MockHttpServletResponse();
        filter.doFilterInternal(blankHeaderReq, blankHeaderRes, (req, res) -> {});
        assertThat(blankHeaderRes.getHeader(CorrelationIdFilter.HEADER)).isNotBlank();
    }
}
