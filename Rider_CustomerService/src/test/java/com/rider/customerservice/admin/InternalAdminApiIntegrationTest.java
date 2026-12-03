package com.rider.customerservice.admin;

import com.rider.customerservice.admin.service.AdminCustomerService;
import com.rider.customerservice.customer.entity.AccountStatus;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.rating.entity.DriverRatingFeedbackEntity;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end (MockMvc + H2) coverage of the service-token secured /api/v1/internal/admin/**
 * endpoints: auth rejection, list/search/status filter/paging, get, suspend, reactivate, stats,
 * and batch driver-rating summaries.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InternalAdminApiIntegrationTest {

    private static final String TOKEN_HEADER = "X-Rider-Service-Token";
    private static final String TOKEN = "test-internal-service-token";
    private static final String BASE = "/api/v1/internal/admin";
    private static final ZoneId ZONE = ZoneId.systemDefault();
    /** "Now" for stats/suspend: 2026-09-15 12:00 in the JVM zone. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 9, 15, 12, 0);

    @Autowired private MockMvc mockMvc;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private DriverRatingFeedbackRepository ratingRepository;
    @Autowired private AdminCustomerService adminCustomerService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanTables();
        adminCustomerService.setClock(Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE));
    }

    @AfterEach
    void tearDown() {
        adminCustomerService.setClock(Clock.system(ZONE));
        cleanTables();
    }

    private void cleanTables() {
        jdbcTemplate.update("delete from customer_fcm_tokens");
        jdbcTemplate.update("delete from customer_ride_preferences");
        jdbcTemplate.update("delete from customers");
        jdbcTemplate.update("delete from user_feedbacks");
    }

    private CustomerEntity customer(String id, String name, String phone, String email,
                                    AccountStatus status, LocalDateTime createdAt) {
        return customerRepository.save(CustomerEntity.builder()
                .id(id).name(name).phoneNumber(phone).email(email).city("Dhaka")
                .status(status).createdAt(createdAt).updatedAt(createdAt)
                .build());
    }

    private void rating(String driverId, int value) {
        ratingRepository.save(DriverRatingFeedbackEntity.builder()
                .id(UUID.randomUUID().toString()).driverId(driverId).customerId("c").rideId("r")
                .rating(value).createdAt(NOW).build());
    }

    // ── auth ────────────────────────────────────────────────────────────────

    @Test
    void internalEndpointsRejectMissingOrWrongServiceToken() throws Exception {
        mockMvc.perform(get(BASE + "/customers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE + "/customers").header(TOKEN_HEADER, "wrong"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(BASE + "/customers/x/suspend").header(TOKEN_HEADER, "wrong"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE + "/ratings/drivers").param("driverIds", "d1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void endUserJwtIsNotAcceptedOnInternalEndpointsButStillWorksElsewhere() throws Exception {
        customer("cust-jwt", "Jwt User", "+8800000000", null, AccountStatus.ACTIVE, NOW);
        String jwt = Jwts.builder().subject("cust-jwt").claim("role", "SERVICE")
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(
                        "test-secret-key-for-customer-service-min-32-chars-long".getBytes(StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(get(BASE + "/customers").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isUnauthorized());
        // JWT chain unchanged: no token -> 401, valid JWT -> passes security (not 401/403).
        mockMvc.perform(get("/api/v1/customer/customers/cust-jwt")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/customer/customers/cust-jwt").header("Authorization", "Bearer " + jwt))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403));
        // Service token does not grant access to the JWT-protected API.
        mockMvc.perform(get("/api/v1/customer/customers/cust-jwt").header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isUnauthorized());
    }

    // ── list / search / filter / paging ─────────────────────────────────────

    @Test
    void listSortsByCreatedAtDescAndPages() throws Exception {
        IntStream.range(0, 5).forEach(i -> customer("c" + i, "Name" + i, "+88017" + i, null,
                AccountStatus.ACTIVE, NOW.minusDays(i)));

        mockMvc.perform(get(BASE + "/customers").param("page", "0").param("size", "2").header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].id").value("c0"))
                .andExpect(jsonPath("$.content[1].id").value("c1"))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.currentPage").value(0))
                .andExpect(jsonPath("$.pageSize").value(2));

        mockMvc.perform(get(BASE + "/customers").param("page", "2").param("size", "2").header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value("c4"))
                .andExpect(jsonPath("$.currentPage").value(2));

        mockMvc.perform(get(BASE + "/customers").param("size", "1000").header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.pageSize").value(100));
    }

    @Test
    void searchMatchesNamePhoneEmailCaseInsensitively() throws Exception {
        customer("a", "Rahim Uddin", "+8801711111111", "rahim@example.com", AccountStatus.ACTIVE, NOW);
        customer("b", "Karim", "+8801822222222", "KARIM@Mail.com", AccountStatus.ACTIVE, NOW.minusDays(1));
        customer("c", "Salma", "+8801933333333", null, AccountStatus.SUSPENDED, NOW.minusDays(2));

        mockMvc.perform(get(BASE + "/customers").param("search", "rAhIm").header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("a"));
        mockMvc.perform(get(BASE + "/customers").param("search", "mail.COM").header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("b"));
        mockMvc.perform(get(BASE + "/customers").param("search", "01933").header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("c"));
        mockMvc.perform(get(BASE + "/customers").param("search", "%").header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void statusFilterAndUnknownStatus() throws Exception {
        customer("a", "A", "1", null, AccountStatus.ACTIVE, NOW);
        customer("b", "B", "2", null, AccountStatus.SUSPENDED, NOW.minusDays(1));
        customer("c", "C", "3", null, AccountStatus.BANNED, NOW.minusDays(2));
        customer("d", "D", "4", null, null, NOW.minusDays(3)); // legacy NULL status = ACTIVE

        mockMvc.perform(get(BASE + "/customers").param("status", "SUSPENDED").header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("b"))
                .andExpect(jsonPath("$.content[0].status").value("SUSPENDED"));
        mockMvc.perform(get(BASE + "/customers").param("status", "active").header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[1].status").value("ACTIVE"));
        mockMvc.perform(get(BASE + "/customers").param("status", "BANNED").param("search", "c")
                        .header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get(BASE + "/customers").param("status", "DELETED").header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    // ── get / suspend / reactivate ──────────────────────────────────────────

    @Test
    void getReturnsCustomerOr404() throws Exception {
        customer("cust-1", "Rahim", "+8801711111111", "r@example.com", AccountStatus.ACTIVE, NOW);

        mockMvc.perform(get(BASE + "/customers/cust-1").header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("cust-1"))
                .andExpect(jsonPath("$.name").value("Rahim"))
                .andExpect(jsonPath("$.phoneNumber").value("+8801711111111"))
                .andExpect(jsonPath("$.email").value("r@example.com"))
                .andExpect(jsonPath("$.city").value("Dhaka"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.suspendedUntil").value(nullValue()))
                .andExpect(jsonPath("$.createdAt").value(NOW.atZone(ZONE).toInstant().toString()));

        mockMvc.perform(get(BASE + "/customers/missing").header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void suspendThenReactivate() throws Exception {
        customer("cust-1", "Rahim", "+8801711111111", null, AccountStatus.ACTIVE, NOW.minusDays(10));
        String until = NOW.plusDays(7).atZone(ZONE).toInstant().toString();

        mockMvc.perform(post(BASE + "/customers/cust-1/suspend").header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Abusive behaviour\",\"adminUserId\":\"admin-7\",\"until\":\"" + until + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.suspendedUntil").value(until))
                .andExpect(jsonPath("$.suspensionReason").value("Abusive behaviour"))
                .andExpect(jsonPath("$.suspendedBy").value("admin-7"))
                .andExpect(jsonPath("$.updatedAt").value(NOW.atZone(ZONE).toInstant().toString()));

        CustomerEntity stored = customerRepository.findById("cust-1").orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(AccountStatus.SUSPENDED);
        assertThat(stored.getSuspendedUntil()).isEqualTo(NOW.plusDays(7));

        mockMvc.perform(post(BASE + "/customers/cust-1/reactivate").header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"adminUserId\":\"admin-7\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.suspendedUntil").value(nullValue()))
                .andExpect(jsonPath("$.suspensionReason").value(nullValue()))
                .andExpect(jsonPath("$.suspendedBy").value(nullValue()));

        stored = customerRepository.findById("cust-1").orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(stored.getSuspendedUntil()).isNull();
    }

    @Test
    void suspendIndefinitelyValidationAndNotFound() throws Exception {
        customer("cust-1", "Rahim", "1", null, AccountStatus.ACTIVE, NOW);

        mockMvc.perform(post(BASE + "/customers/cust-1/suspend").header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"fraud\",\"adminUserId\":\"a\",\"until\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.suspendedUntil").value(nullValue()));

        String past = NOW.minusDays(1).atZone(ZONE).toInstant().toString();
        mockMvc.perform(post(BASE + "/customers/cust-1/suspend").header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"until\":\"" + past + "\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(BASE + "/customers/cust-1/suspend").header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"until\":\"not-a-date\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(BASE + "/customers/missing/suspend").header(TOKEN_HEADER, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(BASE + "/customers/missing/reactivate").header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isNotFound());
    }

    // ── stats ───────────────────────────────────────────────────────────────

    @Test
    void statsCountsByStatusAndMonth() throws Exception {
        customer("old", "Old", "1", null, AccountStatus.ACTIVE, LocalDateTime.of(2025, 12, 5, 10, 0));
        customer("apr", "Apr", "2", null, AccountStatus.SUSPENDED, LocalDateTime.of(2026, 4, 1, 0, 0));
        customer("jul", "Jul", "3", null, AccountStatus.BANNED, LocalDateTime.of(2026, 7, 31, 23, 59));
        customer("sep1", "Sep1", "4", null, AccountStatus.ACTIVE, LocalDateTime.of(2026, 9, 1, 0, 0));
        customer("sep2", "Sep2", "5", null, null, LocalDateTime.of(2026, 9, 14, 8, 0));

        mockMvc.perform(get(BASE + "/customers/stats").param("months", "6").header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.active").value(3))
                .andExpect(jsonPath("$.suspended").value(1))
                .andExpect(jsonPath("$.banned").value(1))
                .andExpect(jsonPath("$.monthly", hasSize(6)))
                .andExpect(jsonPath("$.monthly[0].month").value("2026-04"))
                .andExpect(jsonPath("$.monthly[0].newCustomers").value(1))
                .andExpect(jsonPath("$.monthly[0].cumulative").value(2))
                .andExpect(jsonPath("$.monthly[1].month").value("2026-05"))
                .andExpect(jsonPath("$.monthly[1].newCustomers").value(0))
                .andExpect(jsonPath("$.monthly[1].cumulative").value(2))
                .andExpect(jsonPath("$.monthly[3].month").value("2026-07"))
                .andExpect(jsonPath("$.monthly[3].newCustomers").value(1))
                .andExpect(jsonPath("$.monthly[3].cumulative").value(3))
                .andExpect(jsonPath("$.monthly[5].month").value("2026-09"))
                .andExpect(jsonPath("$.monthly[5].newCustomers").value(2))
                .andExpect(jsonPath("$.monthly[5].cumulative").value(5));

        mockMvc.perform(get(BASE + "/customers/stats").header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.monthly", hasSize(6)));
        mockMvc.perform(get(BASE + "/customers/stats").param("months", "1").header(TOKEN_HEADER, TOKEN))
                .andExpect(jsonPath("$.monthly", hasSize(1)))
                .andExpect(jsonPath("$.monthly[0].month").value("2026-09"));
    }

    // ── ratings ─────────────────────────────────────────────────────────────

    @Test
    void driverRatingSummariesGroupedInRequestOrder() throws Exception {
        rating("d1", 5);
        rating("d1", 4);
        rating("d2", 3);

        mockMvc.perform(get(BASE + "/ratings/drivers").param("driverIds", "d2, d1,d3,d1").header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].driverId").value("d2"))
                .andExpect(jsonPath("$[0].averageRating").value(3.0))
                .andExpect(jsonPath("$[0].ratingCount").value(1))
                .andExpect(jsonPath("$[1].driverId").value("d1"))
                .andExpect(jsonPath("$[1].averageRating").value(4.5))
                .andExpect(jsonPath("$[1].ratingCount").value(2))
                .andExpect(jsonPath("$[2].driverId").value("d3"))
                .andExpect(jsonPath("$[2].averageRating").value(0.0))
                .andExpect(jsonPath("$[2].ratingCount").value(0));

        mockMvc.perform(get(BASE + "/ratings/drivers").header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        String tooMany = IntStream.range(0, 501).mapToObj(i -> "d" + i).collect(Collectors.joining(","));
        mockMvc.perform(get(BASE + "/ratings/drivers").param("driverIds", tooMany).header(TOKEN_HEADER, TOKEN))
                .andExpect(status().isBadRequest());
    }
}
