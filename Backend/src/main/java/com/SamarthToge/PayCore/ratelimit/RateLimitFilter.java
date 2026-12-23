package com.SamarthToge.PayCore.ratelimit;

import com.SamarthToge.PayCore.security.AuthenticatedUser;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;

/**
 * Per-user / per-IP sliding-window rate limiter emitting RFC 7807 429 responses when throttled.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter rateLimiter;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<MeterRegistry> meterRegistryProvider;
    private final boolean enabled;
    private final int defaultLimit;
    private final int walletMutationLimit;
    private final Duration window;

    public RateLimitFilter(
            RateLimiter rateLimiter,
            ObjectMapper objectMapper,
            ObjectProvider<MeterRegistry> meterRegistryProvider,
            @Value("${paycore.rate-limit.enabled:true}") boolean enabled,
            @Value("${paycore.rate-limit.default-limit:100}") int defaultLimit,
            @Value("${paycore.rate-limit.wallet-mutation-limit:30}") int walletMutationLimit,
            @Value("${paycore.rate-limit.window-seconds:60}") long windowSeconds
    ) {
        this.rateLimiter = rateLimiter;
        this.objectMapper = objectMapper;
        this.meterRegistryProvider = meterRegistryProvider;
        this.enabled = enabled;
        this.defaultLimit = defaultLimit;
        this.walletMutationLimit = walletMutationLimit;
        this.window = Duration.ofSeconds(Math.max(1L, windowSeconds));
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled || HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        return uri == null || !uri.startsWith("/api/v1/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        boolean isWalletMutation = isWalletMutationEndpoint(request);
        int limit = isWalletMutation ? walletMutationLimit : defaultLimit;
        String bucket = isWalletMutation ? "wallet-write" : "api";
        String rateKey = resolveSubjectKey(request) + ":" + bucket;

        RateLimitDecision decision = rateLimiter.tryConsume(rateKey, limit, window);
        response.setHeader("X-RateLimit-Limit", String.valueOf(decision.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));

        if (!decision.allowed()) {
            recordRejectedMetric(bucket);
            writeTooManyRequestsProblem(response, request.getRequestURI(), decision.retryAfterSeconds());
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isWalletMutationEndpoint(HttpServletRequest request) {
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return false;
        }
        String uri = request.getRequestURI();
        return "/api/v1/wallets/transfers".equals(uri) || uri.startsWith("/api/v1/wallets/me/topups/");
    }

    private String resolveSubjectKey(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof AuthenticatedUser user) {
            return "user:" + user.userId();
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            String clientIp = comma > 0 ? forwarded.substring(0, comma).trim() : forwarded.trim();
            return "ip:" + clientIp;
        }
        return "ip:" + request.getRemoteAddr();
    }

    private void recordRejectedMetric(String bucket) {
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        if (registry != null) {
            registry.counter("paycore.ratelimit.rejected", "bucket", bucket).increment();
        }
    }

    private void writeTooManyRequestsProblem(
            HttpServletResponse response,
            String instancePath,
            long retryAfterSeconds
    ) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.TOO_MANY_REQUESTS,
                "Rate limit exceeded. Retry after " + retryAfterSeconds + " seconds."
        );
        problem.setTitle("Rate Limit Exceeded");
        problem.setType(URI.create("https://paycore.local/errors/rate-limited"));
        problem.setInstance(URI.create(instancePath));
        problem.setProperty("timestamp", Instant.now().toString());
        problem.setProperty("retryAfterSeconds", retryAfterSeconds);

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}
