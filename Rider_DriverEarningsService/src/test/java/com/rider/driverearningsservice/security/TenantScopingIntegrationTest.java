package com.rider.driverearningsservice.security;


import com.rider.driverearningsservice.shared.money.Money;
import com.rider.driverearningsservice.earnings.service.EarningsCalculator;
import com.rider.driverearningsservice.incentive.entity.DriverIncentiveEntity;
import com.rider.driverearningsservice.incentive.repository.DriverIncentiveRepository;
import com.rider.driverearningsservice.payout.dto.DriverPayoutRequest;
import com.rider.driverearningsservice.payout.entity.DriverPayoutEntity;
import com.rider.driverearningsservice.payout.repository.DriverPayoutRepository;
import com.rider.driverearningsservice.payout.service.DriverPayoutService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Organization separation of payouts and incentives: stamping on creation, scoping on every read. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantScopingIntegrationTest {

    private static final String SECRET = "test-secret-key-for-driver-earnings-service-min-32-chars-long";
    private static final LocalDate WEEK = LocalDate.of(2026, 10, 5);

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private DriverPayoutRepository payoutRepository;
    @Autowired private DriverIncentiveRepository incentiveRepository;
    @Autowired private DriverPayoutService payoutService;
    @MockBean private EarningsCalculator earningsCalculator;

    @BeforeEach
    void setUp() {
        clean();
        when(earningsCalculator.availableForPayout(any(), any())).thenReturn(new BigDecimal("1000.00"));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        clean();
    }

    private void clean() {
        jdbcTemplate.update("delete from driver_payouts");
        jdbcTemplate.update("delete from driver_incentives");
    }

    private static void as(AuthPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private static String token(String userId, String tenantId) {
        var builder = Jwts.builder().subject(userId).claim("role", "DRIVER")
                .expiration(new Date(System.currentTimeMillis() + 60_000));
        if (tenantId != null) {
            builder.claim("tenantId", tenantId);
        }
        return "Bearer " + builder.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private void payout(String id, String status, String amount, String tenantId) {
        payoutRepository.save(DriverPayoutEntity.builder().id(id).driverId("drv-1").requestedAmount(new BigDecimal(amount))
                .status(status).tenantId(tenantId).requestedAt(LocalDateTime.of(2026, 10, 1, 10, 0)).build());
    }

    private void incentive(String id, String tenantId) {
        incentiveRepository.save(DriverIncentiveEntity.builder().id(id).driverId("drv-1").ruleName("R" + id)
                .weekStartDate(WEEK).tenantId(tenantId).build());
    }

    @Test
    void payoutRequestIsStampedWithTheCallersOrganization() {
        as(new AuthPrincipal("drv-1", "DRIVER", "org-a"));
        var request = new DriverPayoutRequest(Money.of(new BigDecimal("100.00"), "INR"), "Jane", "1234567890", "IFSC0001", "Bank");

        var created = payoutService.requestPayout("drv-1", request, "Bearer t");

        assertThat(payoutRepository.findTop50ByDriverIdOrderByRequestedAtDesc("drv-1"))
                .extracting(DriverPayoutEntity::getId, DriverPayoutEntity::getTenantId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(created.id(), "org-a"));
    }

    @Test
    void payoutByAUserWithoutOrganizationOrNoCallerStoresNull() {
        as(new AuthPrincipal("drv-1", "DRIVER"));
        var request = new DriverPayoutRequest(Money.of(new BigDecimal("100.00"), "INR"), "Jane", "1234567890", "IFSC0001", "Bank");
        payoutService.requestPayout("drv-1", request, "Bearer t");
        assertThat(payoutRepository.findTop50ByDriverIdOrderByRequestedAtDesc("drv-1"))
                .singleElement().extracting(DriverPayoutEntity::getTenantId).isNull();
    }

    @Test
    void payoutsOfAnotherOrganizationAreAbsentFromHistoryPendingCheckAndSum() {
        payout("p-a", "COMPLETED", "100.00", "org-a");
        payout("p-b", "COMPLETED", "300.00", "org-b");
        payout("p-n", "COMPLETED", "5.00", null);
        payout("p-b-pending", "PENDING", "50.00", "org-b");

        as(new AuthPrincipal("drv-1", "DRIVER", "org-a"));
        assertThat(payoutRepository.findTop50ByDriverIdOrderByRequestedAtDesc("drv-1"))
                .extracting(DriverPayoutEntity::getId).containsExactlyInAnyOrder("p-a", "p-n");
        assertThat(payoutRepository.sumCompletedAmountByDriverId("drv-1")).isEqualByComparingTo("105.00");
        assertThat(payoutRepository.existsByDriverIdAndStatus("drv-1", "PENDING")).isFalse();

        as(new AuthPrincipal("drv-1", "DRIVER", "org-b"));
        assertThat(payoutRepository.sumCompletedAmountByDriverId("drv-1")).isEqualByComparingTo("305.00");
        assertThat(payoutRepository.existsByDriverIdAndStatus("drv-1", "PENDING")).isTrue();

        as(new AuthPrincipal("drv-1", "DRIVER"));
        assertThat(payoutRepository.sumCompletedAmountByDriverId("drv-1")).isEqualByComparingTo("5.00");
        assertThat(payoutRepository.existsByDriverIdAndStatus("drv-1", "PENDING")).isFalse();

        as(new AuthPrincipal("internal-service", AuthPrincipal.SERVICE_ROLE, null));
        assertThat(payoutRepository.sumCompletedAmountByDriverId("drv-1")).isEqualByComparingTo("405.00");
        assertThat(payoutRepository.existsByDriverIdAndStatus("drv-1", "PENDING")).isTrue();
    }

    @Test
    void incentivesOfAnotherOrganizationAreAbsent() {
        incentive("i-a", "org-a");
        incentive("i-b", "org-b");
        incentive("i-n", null);

        as(new AuthPrincipal("drv-1", "DRIVER", "org-a"));
        assertThat(incentiveRepository.findByDriverId("drv-1")).extracting(DriverIncentiveEntity::getId)
                .containsExactlyInAnyOrder("i-a", "i-n");
        assertThat(incentiveRepository.findByDriverIdAndWeekStartDate("drv-1", WEEK)).hasSize(2);

        as(new AuthPrincipal("drv-1", "DRIVER"));
        assertThat(incentiveRepository.findByDriverId("drv-1")).extracting(DriverIncentiveEntity::getId)
                .containsExactly("i-n");

        SecurityContextHolder.clearContext();
        assertThat(incentiveRepository.findByDriverId("drv-1")).hasSize(3);
    }

    @Test
    void tokenOrganizationClaimLimitsTheHttpPayoutHistory() throws Exception {
        payout("p-a", "COMPLETED", "100.00", "org-a");
        payout("p-b", "COMPLETED", "300.00", "org-b");
        String url = "/api/v1/driver-earnings/drivers/drv-1/payout-requests";

        mockMvc.perform(get(url).header("Authorization", token("drv-1", "org-a")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value("p-a"));
        mockMvc.perform(get(url).header("Authorization", token("drv-1", "org-b")))
                .andExpect(jsonPath("$[0].id").value("p-b"));
        mockMvc.perform(get(url).header("Authorization", token("drv-1", null)))
                .andExpect(jsonPath("$", hasSize(0)));
    }
}
