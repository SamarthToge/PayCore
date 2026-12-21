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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PayCoreApiIntegrationTest {

    private static final String TEST_ISSUER = "api.paycore.local";
    private static final String EPHEMERAL_TEST_SECRET = generateEphemeralSecret();

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @DynamicPropertySource
    static void registerJwtProperties(DynamicPropertyRegistry registry) {
        registry.add("security.jwt.secret", () -> EPHEMERAL_TEST_SECRET);
        registry.add("security.jwt.issuer", () -> TEST_ISSUER);
    }

    @BeforeEach
    void setUpMockMvc() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void unauthenticatedRequestsReturnRfc7807UnauthorizedProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/transactions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.title", is("Unauthorized")))
                .andExpect(jsonPath("$.instance", is("/api/v1/transactions")));
    }

    @Test
    void openApiDocsEndpointIsAccessibleAndDocumentsPhase1Paths() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi", containsString("3.")))
                .andExpect(jsonPath("$.paths['/api/v1/transactions']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/goals']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/loans']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/dashboard/summary']").exists());
    }

    @Test
    void transactionLifecycleValidationConflictAndUserIsolationWork() throws Exception {
        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();
        String tokenA = issueAccessToken(userA, "alice@paycore.local");
        String tokenB = issueAccessToken(userB, "bob@paycore.local");

        // Create account for user A with 100,000 paise (INR 1,000.00)
        String accountBody = objectMapper.writeValueAsString(Map.of(
                "name", "Primary Bank",
                "accountType", "BANK",
                "initialBalancePaise", 100_000L
        ));
        MvcResult accountResult = mockMvc.perform(post("/api/v1/accounts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(accountBody))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.balancePaise", is(100_000)))
                .andReturn();
        String accountId = readId(accountResult);

        // Validation error returns RFC 7807 ProblemDetail with field errors
        String invalidTx = objectMapper.writeValueAsString(Map.of(
                "accountId", accountId,
                "type", "EXPENSE",
                "categoryName", "",
                "amountPaise", -500L
        ));
        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidTx))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title", is("Validation Failed")))
                .andExpect(jsonPath("$.errors.categoryName").exists())
                .andExpect(jsonPath("$.errors.amountPaise").exists());

        // Overdraft expense returns 409 Conflict ProblemDetail
        String overdraftTx = objectMapper.writeValueAsString(Map.of(
                "accountId", accountId,
                "type", "EXPENSE",
                "categoryName", "Electronics",
                "amountPaise", 250_000L
        ));
        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overdraftTx))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title", is("Business Rule Conflict")))
                .andExpect(jsonPath("$.detail", containsString("Insufficient")));

        // Create valid EXPENSE of 35,000 paise -> balance becomes 65,000
        String validExpense = objectMapper.writeValueAsString(Map.of(
                "accountId", accountId,
                "type", "EXPENSE",
                "categoryName", "Groceries",
                "amountPaise", 35_000L,
                "description", "Fresh market"
        ));
        MvcResult txResult = mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validExpense))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amountPaise", is(35_000)))
                .andExpect(jsonPath("$.categoryName", is("Groceries")))
                .andReturn();
        String txId = readId(txResult);

        mockMvc.perform(get("/api/v1/accounts/" + accountId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balancePaise", is(65_000)));

        // Category filter endpoint
        mockMvc.perform(get("/api/v1/transactions/category/groceries")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(txId)));

        // Cross-user IDOR attempt returns 404 ProblemDetail
        mockMvc.perform(get("/api/v1/transactions/" + txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title", is("Resource Not Found")));

        // Update transaction to 20,000 paise -> balance becomes 80,000
        String updateExpense = objectMapper.writeValueAsString(Map.of(
                "type", "EXPENSE",
                "categoryName", "Groceries",
                "amountPaise", 20_000L,
                "description", "Adjusted receipt"
        ));
        mockMvc.perform(put("/api/v1/transactions/" + txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateExpense))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountPaise", is(20_000)));

        mockMvc.perform(get("/api/v1/accounts/" + accountId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balancePaise", is(80_000)));

        // Delete transaction -> balance restores to 100,000
        mockMvc.perform(delete("/api/v1/transactions/" + txId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/accounts/" + accountId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balancePaise", is(100_000)));
    }

    @Test
    void goalsLoansAndDashboardSummaryAggregateCorrectly() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = issueAccessToken(userId, "samarth@paycore.local");

        // Create account + income + expense in current UTC month
        MvcResult accRes = mockMvc.perform(post("/api/v1/accounts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Main UPI",
                                "accountType", "UPI",
                                "initialBalancePaise", 50_000L
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String accountId = readId(accRes);

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountId", accountId,
                                "type", "INCOME",
                                "categoryName", "Salary",
                                "amountPaise", 200_000L
                        ))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "accountId", accountId,
                                "type", "EXPENSE",
                                "categoryName", "Rent",
                                "amountPaise", 75_000L
                        ))))
                .andExpect(status().isCreated());

        // Goal creation and partial + completing contribution
        MvcResult goalRes = mockMvc.perform(post("/api/v1/goals")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Laptop Upgrade",
                                "category", "Tech",
                                "targetAmountPaise", 100_000L,
                                "initialSavedAmountPaise", 40_000L,
                                "targetDate", LocalDate.now().plusMonths(3).toString()
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("ACTIVE")))
                .andExpect(jsonPath("$.progressPercent", is(40.0)))
                .andReturn();
        String goalId = readId(goalRes);

        mockMvc.perform(patch("/api/v1/goals/" + goalId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("contributionPaise", 60_000L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.savedAmountPaise", is(100_000)))
                .andExpect(jsonPath("$.status", is("COMPLETED")));

        // Loan creation, search, partial repayment, and overpayment rejection
        MvcResult loanRes = mockMvc.perform(post("/api/v1/loans")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "counterpartyName", "Rohan",
                                "direction", "LENT",
                                "category", "Friends",
                                "amountPaise", 50_000L
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remainingAmountPaise", is(50_000)))
                .andReturn();
        String loanId = readId(loanRes);

        mockMvc.perform(get("/api/v1/loans").param("name", "roh")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(patch("/api/v1/loans/" + loanId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("paymentPaise", 20_000L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settledAmountPaise", is(20_000)))
                .andExpect(jsonPath("$.remainingAmountPaise", is(30_000)))
                .andExpect(jsonPath("$.status", is("ACTIVE")));

        mockMvc.perform(patch("/api/v1/loans/" + loanId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("paymentPaise", 40_000L))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title", is("Invalid Request")));

        // Dashboard summary check
        String currentMonth = YearMonth.now(ZoneOffset.UTC).toString();
        mockMvc.perform(get("/api/v1/dashboard/summary").param("month", currentMonth)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month", is(currentMonth)))
                .andExpect(jsonPath("$.totalBalancePaise", is(175_000)))
                .andExpect(jsonPath("$.monthlyIncomePaise", is(200_000)))
                .andExpect(jsonPath("$.monthlyExpensePaise", is(75_000)))
                .andExpect(jsonPath("$.netMonthlyCashflowPaise", is(125_000)))
                .andExpect(jsonPath("$.totalGoalTargetPaise", is(100_000)))
                .andExpect(jsonPath("$.totalGoalSavedPaise", is(100_000)))
                .andExpect(jsonPath("$.activeGoalsCount", is(0)))
                .andExpect(jsonPath("$.totalLentOutstandingPaise", is(30_000)))
                .andExpect(jsonPath("$.totalBorrowedOutstandingPaise", is(0)))
                .andExpect(jsonPath("$.activeLoansCount", is(1)))
                .andExpect(jsonPath("$.categoryBreakdown", hasSize(2)));
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("id").asString();
    }

    private String issueAccessToken(UUID userId, String email) {
        Instant now = Instant.now();
        SecretKey key = Keys.hmacShaKeyFor(EPHEMERAL_TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userId.toString())
                .issuer(TEST_ISSUER)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(3600)))
                .claims(Map.of(
                        "email", email,
                        "roles", List.of("ROLE_USER"),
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
