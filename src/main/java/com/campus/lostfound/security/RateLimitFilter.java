package com.campus.lostfound.security;

import com.campus.lostfound.dto.ApiResponse;
import com.campus.lostfound.exception.RateLimitExceededException;
import com.campus.lostfound.service.RateLimitingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitingService rateLimitingService;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(RateLimitingService rateLimitingService, ObjectMapper objectMapper) {
        this.rateLimitingService = rateLimitingService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String method = request.getMethod();
        String uri = request.getRequestURI();

        if ("POST".equalsIgnoreCase(method) && uri != null && isRateLimitedPath(uri)) {
            String clientIp = resolveClientIp(request);
            String bucket = uri + ":" + clientIp;
            try {
                rateLimitingService.checkLimit(bucket);
            } catch (RateLimitExceededException ex) {
                if (uri.startsWith("/api/")) {
                    response.setStatus(429);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    objectMapper.writeValue(response.getWriter(), ApiResponse.error(ex.getMessage()));
                } else {
                    response.sendRedirect("/login?ratelimit=true");
                }
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean isRateLimitedPath(String uri) {
        return uri.equals("/login")
                || uri.equals("/register")
                || uri.equals("/verify-email")
                || uri.equals("/resend-otp")
                || uri.startsWith("/api/auth/")
                || uri.startsWith("/api/profile/mobile/");
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
