package com.railway.infrastructure.monitoring;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER_CORRELATION_ID = "X-Correlation-Id";
    public static final String HEADER_REQUEST_ID = "X-Request-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            CorrelationContext.init(
                    request.getHeader(HEADER_CORRELATION_ID),
                    request.getHeader(HEADER_REQUEST_ID)
            );
            response.setHeader(HEADER_CORRELATION_ID, CorrelationContext.getCorrelationId());
            response.setHeader(HEADER_REQUEST_ID, CorrelationContext.getRequestId());
            filterChain.doFilter(request, response);
        } finally {
            CorrelationContext.clear();
        }
    }
}
