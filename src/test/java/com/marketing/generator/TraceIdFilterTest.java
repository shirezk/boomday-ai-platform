package com.marketing.generator;

import com.marketing.generator.config.TraceIdFilter;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    @Test
    void generatesTraceIdAndEchoesHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/user/me");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] observed = new String[1];

        filter.doFilter(request, response, (req, res) -> observed[0] = MDC.get(TraceIdFilter.TRACE_ID));

        assertNotNull(observed[0]);
        assertEquals(32, observed[0].length());
        assertEquals(observed[0], response.getHeader(TraceIdFilter.TRACE_HEADER));
        assertNull(MDC.get(TraceIdFilter.TRACE_ID), "请求结束后应清理 MDC");
    }

    @Test
    void keepsUpstreamTraceId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/user/me");
        request.addHeader(TraceIdFilter.TRACE_HEADER, "upstream-trace-001");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] observed = new String[1];

        filter.doFilter(request, response, (req, res) -> observed[0] = MDC.get(TraceIdFilter.TRACE_ID));

        assertEquals("upstream-trace-001", observed[0]);
        assertEquals("upstream-trace-001", response.getHeader(TraceIdFilter.TRACE_HEADER));
    }

    @Test
    void clearsTraceIdWhenRequestFails() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/user/me");
        MockHttpServletResponse response = new MockHttpServletResponse();

        try {
            filter.doFilter(request, response, (req, res) -> {
                throw new IllegalStateException("boom");
            });
        } catch (Exception e) {
            assertTrue(e instanceof jakarta.servlet.ServletException || "boom".equals(e.getMessage()));
        }

        assertNull(MDC.get(TraceIdFilter.TRACE_ID));
    }
}
