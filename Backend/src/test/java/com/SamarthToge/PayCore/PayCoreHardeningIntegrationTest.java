package com.SamarthToge.PayCore;

import com.SamarthToge.PayCore.observability.RequestCorrelationFilter;
import com.SamarthToge.PayCore.ratelimit.InMemorySlidingWindowRateLimiter;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "paycore.rate-limit.enabled=true",
        "paycore.rate-limit.default-limit=3",
        "paycore.rate-limit.wallet-mutation-limit=2",
        "paycore.rate-limit.window-seconds=60"
})
class PayCoreHardeningIntegrationTest {

    private static final String TEST_ISSUER = "api.paycore.local";
    private static final String EPHEMERAL_JWT_SECRET = generateEphemeralSecret();

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    private InMemorySlidingWindowRateLimiter inMemoryRateLimiter;

    @Value("${server.shutdown}")
    private String serverShutdownMode;

    private MockMvc mockMvc;

    @DynamicPropertySource
    static void registerJwtProperties(DynamicPropertyRegistry registry) {
        registry.add("security.jwt.secret", () -> EPHEMERAL_JWT_SECRET);
        registry.add("security.jwt.issuer", () -> TEST_ISSUER);
    }

    @BeforeEach
    void setUp() {
        inMemoryRateLimiter.resetAll();
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void correlationHeaderActuatorHealthMetricsAndGracefulShutdownWork() throws Exception {
        assertEquals("graceful", serverShutdownMode);

        // Generated correlation ID when header is omitted
        MvcResult autoIdRes = mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UP")))
                .andExpect(header().exists(RequestCorrelationFilter.HEADER_NAME))
                .andReturn();
        String generatedId = autoIdRes.getResponse().getHeader(RequestCorrelationFilter.HEADER_NAME);
        assertNotNull(generatedId);
        assertFalse(generatedId.isBlank());

        // Safe custom correlation ID is echoed back
        mockMvc.perform(get("/actuator/health")
                        .header(RequestCorrelationFilter.HEADER_NAME, "trace-paycore-01"))
                .andExpect(status().isOk())
                .andExpect(header().string(RequestCorrelationFilter.HEADER_NAME, "trace-paycore-01"));

        // Unsafe characters in correlation ID are rejected and replaced with a fresh UUID
        mockMvc.perform(get("/actuator/health")
                        .header(RequestCorrelationFilter.HEADER_NAME, "invalid header!@#"))
                .andExpect(status().isOk())
                .andExpect(header().string(RequestCorrelationFilter.HEADER_NAME, not("invalid header!@#")));

        // Actuator metrics require ADMIN role
        String userToken = issueAccessToken(UUID.randomUUID(), "user@paycore.local", List.of("ROLE_USER"));
        String adminToken = issueAccessToken(UUID.randomUUID(), "admin@paycore.local", List.of("ROLE_ADMIN"));

        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/metrics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isForbidden());

        // Trigger a service call so AOP latency timer is registered in Micrometer
        mockMvc.perform(get("/api/v1/accounts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/metrics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names", hasItem("paycore.service.latency")));
    }

    @Test
    void dashboardCacheAsideHitsAndEvictsOnTransactionMutation() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = issueAccessToken(userId, "cache@paycore.local", List.of("ROLE_USER"));
        String month = YearMonth.now(ZoneOffset.UTC).toString();

        double initialHits = counterCount("paycore.dashboard.cache", "hit");
        double initialMisses = counterCount("paycore.dashboard.cache", "miss");

        // 1st summary read -> cache miss
        mockMvc.perform(get("/api/v1/dashboard/summary").param("month", month)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalBalancePaise", is(0)));
        assertEquals(initialMisses + 1.0, counterCount("paycore.dashboard.cache", "miss"));

        // 2nd summary read -> cache hit
        mockMvc.perform(get("/api/v1/dashboard/summary").param("month", month)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalBalancePaise", is(0)));
        assertEquals(initialHits + 1.0, counterCount("paycore.dashboard.cache", "hit"));

        // Mutate account -> evicts cache -> 3rd summary read reflects new balance
        inMemoryRateLimiter.resetAll();
        MvcResult accRes = mockMvc.perform(post("/api/v1/accounts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Savings",
                                "accountType", "BANK",
                                "initialBalancePaise", 85_000L
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode accNode = objectMapper.readTree(accRes.getResponse().getContentAsString());
        assertNotNull(accNode.get("id").asString());

        mockMvc.perform(get("/api/v1/dashboard/summary").param("month", month)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalBalancePaise", is(85_000)));
        assertEquals(initialMisses + 2.0, counterCount("paycore.dashboard.cache", "miss"));
    }

    @Test
    void slidingWindowRateLimiterReturnsRfc7807429AndIsolatesUsers() throws Exception {
        String userAToken = issueAccessToken(UUID.randomUUID(), "ratelimita@paycore.local", List.of("ROLE_USER"));
        String userBToken = issueAccessToken(UUID.randomUUID(), "ratelimitb@paycore.local", List.of("ROLE_USER"));

        // Default limit = 3 for general API bucket
        mockMvc.perform(get("/api/v1/goals").header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-RateLimit-Limit", "3"))
                .andExpect(header().string("X-RateLimit-Remaining", "2"));

        mockMvc.perform(get("/api/v1/goals").header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-RateLimit-Remaining", "1"));

        mockMvc.perform(get("/api/v1/goals").header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-RateLimit-Remaining", "0"));

        // 4th request for User A is throttled with 429 RFC 7807 ProblemDetail
        mockMvc.perform(get("/api/v1/goals").header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status", is(429)))
                .andExpect(jsonPath("$.title", is("Rate Limit Exceeded")))
                .andExpect(jsonPath("$.retryAfterSeconds", greaterThanOrEqualTo(1)));

        // User B remains unaffected in an isolated rate-limit bucket
        mockMvc.perform(get("/api/v1/goals").header(HttpHeaders.AUTHORIZATION, "Bearer " + userBToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-RateLimit-Remaining", "2"));

        // Stricter wallet mutation bucket (limit = 2) on POST /api/v1/wallets/transfers
        UUID recipientId = UUID.randomUUID();
        String xferBody = objectMapper.writeValueAsString(Map.of(
                "recipientUserId", recipientId.toString(),
                "amountPaise", 100L
        ));
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/wallets/transfers")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBToken)
                            .header("Idempotency-Key", "rl-" + i)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(xferBody))
                    .andExpect(header().string("X-RateLimit-Limit", "2"));
        }
        mockMvc.perform(post("/api/v1/wallets/transfers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBToken)
                        .header("Idempotency-Key", "rl-3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(xferBody))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.title", is("Rate Limit Exceeded")));

        assertTrue(meterRegistry.find("paycore.service.latency").timers().stream().findAny().isPresent());
    }

    private double counterCount(String name, String resultTag) {
        var counter = meterRegistry.find(name).tag("result", resultTag).counter();
        return counter == null ? 0.0 : counter.count();
    }

    private String issueAccessToken(UUID userId, String email, List<String> roles) {
        Instant now = Instant.now();
        SecretKey key = Keys.hmacShaKeyFor(EPHEMERAL_JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userId.toString())
                .issuer(TEST_ISSUER)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(3600)))
                .claims(Map.of(
                        "email", email,
                        "roles", roles,
                        "type", "access"
                ))
                .signWith(key)
                .compact();
    }

    private static String generateEphemeralSecret() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
