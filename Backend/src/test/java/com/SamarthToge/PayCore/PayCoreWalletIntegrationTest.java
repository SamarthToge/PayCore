package com.SamarthToge.PayCore;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class PayCoreWalletIntegrationTest {

    private static final String TEST_ISSUER = "api.paycore.local";
    private static final String EPHEMERAL_JWT_SECRET = generateEphemeralSecret();
    private static final String EPHEMERAL_RAZORPAY_KEY_ID = "rzp_test_ephemeral";
    private static final String EPHEMERAL_RAZORPAY_SECRET = generateEphemeralSecret();

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("security.jwt.secret", () -> EPHEMERAL_JWT_SECRET);
        registry.add("security.jwt.issuer", () -> TEST_ISSUER);
        registry.add("razorpay.key-id", () -> EPHEMERAL_RAZORPAY_KEY_ID);
        registry.add("razorpay.key-secret", () -> EPHEMERAL_RAZORPAY_SECRET);
        registry.add("razorpay.test-mode", () -> "true");
    }

    @BeforeEach
    void setUpMockMvc() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void walletTopUpTransferIdempotencyAndReconciliationFlowEndToEnd() throws Exception {
        UUID aliceId = UUID.randomUUID();
        UUID bobId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        String aliceToken = issueAccessToken(aliceId, "alice@paycore.local", List.of("ROLE_USER"));
        String bobToken = issueAccessToken(bobId, "bob@paycore.local", List.of("ROLE_USER"));
        String adminToken = issueAccessToken(adminId, "admin@paycore.local", List.of("ROLE_ADMIN"));

        // Provision wallets for Alice and Bob; duplicate wallet creation fails with 409
        mockMvc.perform(post("/api/v1/wallets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balancePaise", is(0)))
                .andExpect(jsonPath("$.currency", is("INR")))
                .andExpect(jsonPath("$.status", is("ACTIVE")));

        mockMvc.perform(post("/api/v1/wallets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title", is("Business Rule Conflict")));

        mockMvc.perform(post("/api/v1/wallets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isCreated());

        // Create Razorpay test-mode top-up order for 100,000 paise (INR 1,000.00)
        MvcResult orderResult = mockMvc.perform(post("/api/v1/wallets/me/topups/order")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amountPaise", 100_000L,
                                "currency", "INR"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amountPaise", is(100_000)))
                .andExpect(jsonPath("$.testMode", is(true)))
                .andReturn();
        String razorpayOrderId = readString(orderResult, "razorpayOrderId");
        String razorpayPaymentId = "pay_test_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        // Forged signature must fail with 400 ProblemDetail and zero balance change
        mockMvc.perform(post("/api/v1/wallets/me/topups/verify")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "razorpayOrderId", razorpayOrderId,
                                "razorpayPaymentId", razorpayPaymentId,
                                "razorpaySignature", "forged_signature_value"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title", is("Invalid Payment Signature")));

        // Valid signature + Idempotency-Key credits wallet cleanly
        String validSignature = computeRazorpaySignature(razorpayOrderId, razorpayPaymentId);
        String topUpIdemKey = "topup-" + UUID.randomUUID();
        String verifyPayload = objectMapper.writeValueAsString(Map.of(
                "razorpayOrderId", razorpayOrderId,
                "razorpayPaymentId", razorpayPaymentId,
                "razorpaySignature", validSignature
        ));

        MvcResult firstVerify = mockMvc.perform(post("/api/v1/wallets/me/topups/verify")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .header("Idempotency-Key", topUpIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entryType", is("CREDIT")))
                .andExpect(jsonPath("$.operationType", is("TOPUP")))
                .andExpect(jsonPath("$.balanceAfterPaise", is(100_000)))
                .andReturn();

        // Retry with same Idempotency-Key replays cached response without double credit
        MvcResult replayVerify = mockMvc.perform(post("/api/v1/wallets/me/topups/verify")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .header("Idempotency-Key", topUpIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyPayload))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(readString(firstVerify, "id"), readString(replayVerify, "id"));

        // Different Idempotency-Key for already-settled order rejects with 409 Conflict
        mockMvc.perform(post("/api/v1/wallets/me/topups/verify")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .header("Idempotency-Key", "topup-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyPayload))
                .andExpect(status().isConflict());

        // Transfer missing Idempotency-Key returns 400; overdraft returns 409
        mockMvc.perform(post("/api/v1/wallets/transfers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "recipientUserId", bobId.toString(),
                                "amountPaise", 10_000L
                        ))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/wallets/transfers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .header("Idempotency-Key", "overdraft-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "recipientUserId", bobId.toString(),
                                "amountPaise", 500_000L
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", is("Insufficient wallet balance")));

        // Valid P2P transfer of 35,000 paise Alice -> Bob + idempotent replay + key conflict check
        String transferIdemKey = "xfer-" + UUID.randomUUID();
        String transferPayload = objectMapper.writeValueAsString(Map.of(
                "recipientUserId", bobId.toString(),
                "amountPaise", 35_000L,
                "description", "Lunch split"
        ));

        MvcResult transferRes = mockMvc.perform(post("/api/v1/wallets/transfers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .header("Idempotency-Key", transferIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountPaise", is(35_000)))
                .andExpect(jsonPath("$.senderBalanceAfterPaise", is(65_000)))
                .andReturn();
        String groupId = readString(transferRes, "transactionGroupId");

        // Same Idempotency-Key + same payload -> exact replay
        MvcResult replayTransfer = mockMvc.perform(post("/api/v1/wallets/transfers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .header("Idempotency-Key", transferIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferPayload))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(groupId, readString(replayTransfer, "transactionGroupId"));

        // Same Idempotency-Key + DIFFERENT payload -> 409 Conflict
        mockMvc.perform(post("/api/v1/wallets/transfers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .header("Idempotency-Key", transferIdemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "recipientUserId", bobId.toString(),
                                "amountPaise", 40_000L,
                                "description", "Tampered amount"
                        ))))
                .andExpect(status().isConflict());

        // Verify Alice & Bob balances and ledger entries
        mockMvc.perform(get("/api/v1/wallets/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balancePaise", is(65_000)));

        mockMvc.perform(get("/api/v1/wallets/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balancePaise", is(35_000)));

        mockMvc.perform(get("/api/v1/wallets/me/ledger")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Admin reconciliation RBAC: ROLE_USER forbidden, ROLE_ADMIN balanced
        mockMvc.perform(get("/api/v1/wallets/reconcile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/wallets/reconcile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanced", is(true)))
                .andExpect(jsonPath("$.closedLoopDriftPaise", is(0)))
                .andExpect(jsonPath("$.p2pImbalancePaise", is(0)))
                .andExpect(jsonPath("$.mismatchedWalletsCount", is(0)));
    }

    private String readString(MvcResult result, String field) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get(field).asString();
    }

    private String computeRazorpaySignature(String orderId, String paymentId) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(EPHEMERAL_RAZORPAY_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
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
