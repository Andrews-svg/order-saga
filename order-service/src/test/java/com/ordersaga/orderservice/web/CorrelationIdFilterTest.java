package com.ordersaga.orderservice.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doAnswer;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void withHeader_putsHeaderValueInMdc() throws Exception {
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        String correlationId = UUID.randomUUID().toString();
        when(req.getHeader(CorrelationIdFilter.HEADER)).thenReturn(correlationId);

        String[] seenInChain = new String[1];
        doAnswer(inv -> {
            seenInChain[0] = MDC.get(CorrelationIdFilter.MDC_KEY);
            return null;
        }).when(chain).doFilter(req, res);

        filter.doFilterInternal(req, res, chain);

        assertThat(seenInChain[0]).isEqualTo(correlationId);
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
        verify(chain).doFilter(req, res);
    }

    @Test
    void withoutHeader_generatesUuidAndPutsInMdc() throws Exception {
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        when(req.getHeader(CorrelationIdFilter.HEADER)).thenReturn(null);

        String[] seenInChain = new String[1];
        doAnswer(inv -> {
            seenInChain[0] = MDC.get(CorrelationIdFilter.MDC_KEY);
            return null;
        }).when(chain).doFilter(req, res);

        filter.doFilterInternal(req, res, chain);

        assertThat(seenInChain[0]).isNotBlank();
        assertThat(UUID.fromString(seenInChain[0])).isNotNull();
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void clearsMdcInFinally_evenIfChainThrows() throws Exception {
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        when(req.getHeader(CorrelationIdFilter.HEADER)).thenReturn(UUID.randomUUID().toString());
        doAnswer(inv -> { throw new RuntimeException("boom"); }).when(chain).doFilter(req, res);

        try {
            filter.doFilterInternal(req, res, chain);
        } catch (RuntimeException ignored) {
            // expected
        }

        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }
}