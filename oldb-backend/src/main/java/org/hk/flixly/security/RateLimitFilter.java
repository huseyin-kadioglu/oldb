package org.hk.flixly.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;

    public RateLimitFilter(RateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        RateLimitService.Bucket bucket = resolveBucket(request);
        if (bucket != null) {
            String clientKey = clientKey(request);
            if (!rateLimitService.tryConsume(bucket, clientKey)) {
                response.setStatus(429);
                response.setCharacterEncoding("UTF-8");
                response.setContentType("application/json");
                response.getWriter().write(
                        "{\"message\":\"Çok fazla istek. Lütfen biraz sonra tekrar dene.\",\"code\":\"RATE_LIMITED\"}"
                );
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private RateLimitService.Bucket resolveBucket(HttpServletRequest request) {
        String path = request.getRequestURI() == null ? "" : request.getRequestURI();
        String method = request.getMethod() == null ? "" : request.getMethod().toUpperCase();

        if (path.startsWith("/api/auth/login")
                || path.startsWith("/api/auth/signup")
                || path.startsWith("/api/auth/social")
                || path.startsWith("/api/auth/refresh")
                || path.startsWith("/api/auth/forgot-password")
                || path.startsWith("/api/auth/reset-password")
                || path.startsWith("/api/auth/resend-activation")) {
            return RateLimitService.Bucket.AUTH;
        }
        if (HttpMethod.POST.matches(method) && path.equals("/comments")) {
            return RateLimitService.Bucket.COMMENT;
        }
        if (path.startsWith("/send-email")
                || path.startsWith("/profile/change-password")
                || path.startsWith("/profile/avatar")
                || path.startsWith("/profile/account")
                || (HttpMethod.POST.matches(method) && path.startsWith("/userActivity"))) {
            return RateLimitService.Bucket.SENSITIVE;
        }
        return null;
    }

    private String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String remote = request.getRemoteAddr();
        return remote == null || remote.isBlank() ? "unknown" : remote;
    }
}
