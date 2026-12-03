package com.rider.customerservice.security;

import com.rider.customerservice.admin.audit.AdminAuditEvent;
import com.rider.customerservice.admin.audit.AdminAuditPublisher;
import com.rider.customerservice.corporate.dto.CreateCorporateRequest;
import com.rider.customerservice.corporate.service.CorporateService;
import com.rider.customerservice.customer.entity.AccountStatus;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
import com.rider.customerservice.rating.dto.SubmitRatingRequest;
import com.rider.customerservice.rating.repository.DriverRatingFeedbackRepository;
import com.rider.customerservice.rating.service.RatingService;
import com.rider.customerservice.support.dto.CreateSupportTicketRequest;
import com.rider.customerservice.support.entity.SupportTicketEntity;
import com.rider.customerservice.support.repository.SupportTicketRepository;
import com.rider.customerservice.support.service.SupportTicketService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Organization separation across the persistence adapters, the services that stamp records, and the admin API. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantScopingIntegrationTest {

    private static final String SECRET = "test-secret-key-for-customer-service-min-32-chars-long";
    private static final String ADMIN = "/api/v1/customer/admin/customers";
    private static final String INTERNAL_ADMIN = "/api/v1/internal/admin/customers";
    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 1, 1, 10, 0);

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private SupportTicketRepository ticketRepository;
    @Autowired private SupportTicketService ticketService;
    @Autowired private RatingService ratingService;
    @Autowired private DriverRatingFeedbackRepository ratingRepository;
    @Autowired private CorporateService corporateService;
    @MockBean private AdminAuditPublisher auditPublisher;

    @BeforeEach
    void setUp() {
        clean();
        customer("a1", "Asha", "org-a");
        customer("a2", "Ben", "org-a");
        customer("b1", "Cy", "org-b");
        customer("n1", "Legacy", null);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        clean();
    }

    private void clean() {
        jdbcTemplate.update("delete from customer_support_tickets");
        jdbcTemplate.update("delete from user_feedbacks");
        jdbcTemplate.update("delete from corporate_employees");
        jdbcTemplate.update("delete from corporate_accounts");
        jdbcTemplate.update("delete from customer_fcm_tokens");
        jdbcTemplate.update("delete from customer_ride_preferences");
        jdbcTemplate.update("delete from customers");
    }

    private void customer(String id, String name, String tenantId) {
        customerRepository.save(CustomerEntity.builder().id(id).name(name).phoneNumber("+88017" + id)
                .email(id + "@example.com").status(AccountStatus.ACTIVE).tenantId(tenantId)
                .createdAt(CREATED).updatedAt(CREATED).build());
    }

    private static void as(AuthPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private static String token(String userId, String role, String tenantId) {
        var builder = Jwts.builder().subject(userId).claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 60_000));
        if (tenantId != null) {
            builder.claim("tenantId", tenantId);
        }
        return "Bearer " + builder.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    // ---- repository scoping -------------------------------------------------------------------------------------

    @Test
    void customerOfAnotherOrganizationIsNotFoundAndMissingFromListsAndCounts() {
        as(new AuthPrincipal("admin", "SUPER_ADMIN", "org-a"));

        assertThat(customerRepository.findById("a1")).isPresent();
        assertThat(customerRepository.findById("n1")).isPresent();
        assertThat(customerRepository.findById("b1")).isEmpty();
        assertThat(customerRepository.searchForAdmin(null, null, PageRequest.of(0, 50)).getContent())
                .extracting(CustomerEntity::getId).containsExactlyInAnyOrder("a1", "a2", "n1");
        // "cy" matches the legacy customer "Legacy" but not org-b's "Cy".
        assertThat(customerRepository.searchForAdmin("cy", null, PageRequest.of(0, 50)).getContent())
                .extracting(CustomerEntity::getId).containsExactly("n1");
        assertThat(customerRepository.count()).isEqualTo(3);
        assertThat(customerRepository.countByStatus(AccountStatus.ACTIVE)).isEqualTo(3);
        assertThat(customerRepository.countCreatedBefore(CREATED.plusDays(1))).isEqualTo(3);
        assertThat(customerRepository.countCreatedPerMonthSince(CREATED.minusDays(1)).values())
                .containsExactly(3L);
    }

    @Test
    void userWithoutOrganizationSeesOnlyUnownedCustomers() {
        as(new AuthPrincipal("admin", "SUPER_ADMIN"));

        assertThat(customerRepository.findById("n1")).isPresent();
        assertThat(customerRepository.findById("a1")).isEmpty();
        assertThat(customerRepository.count()).isEqualTo(1);
        assertThat(customerRepository.countByStatus(AccountStatus.ACTIVE)).isEqualTo(1);
        assertThat(customerRepository.countCreatedBefore(CREATED.plusDays(1))).isEqualTo(1);
    }

    @Test
    void unrestrictedBackendCallerAndNoCallerSeeEverything() {
        as(new AuthPrincipal("internal-service", AuthPrincipal.SERVICE_ROLE, null));
        assertThat(customerRepository.count()).isEqualTo(4);
        assertThat(customerRepository.findById("b1")).isPresent();
        assertThat(customerRepository.countByStatus(AccountStatus.ACTIVE)).isEqualTo(4);

        SecurityContextHolder.clearContext();
        assertThat(customerRepository.count()).isEqualTo(4);
    }

    @Test
    void serviceCallerWithOrganizationHeaderIsLimitedToIt() {
        as(new AuthPrincipal("internal-service", AuthPrincipal.SERVICE_ROLE, "org-b"));
        assertThat(customerRepository.count()).isEqualTo(2);
        assertThat(customerRepository.findById("a1")).isEmpty();
        assertThat(customerRepository.findById("b1")).isPresent();
    }

    // ---- stamping -----------------------------------------------------------------------------------------------

    @Test
    void supportTicketsAreStampedAndHiddenFromOtherOrganizations() {
        as(new AuthPrincipal("a1", "CUSTOMER", "org-a"));
        var created = ticketService.createTicket(new CreateSupportTicketRequest("a1", "Subject", "Message", null));
        assertThat(ticketRepository.findById(created.id())).get().extracting(SupportTicketEntity::getTenantId)
                .isEqualTo("org-a");
        assertThat(ticketService.getTicketsForCustomer("a1")).hasSize(1);

        as(new AuthPrincipal("b1", "CUSTOMER", "org-b"));
        assertThat(ticketRepository.findById(created.id())).isEmpty();
        assertThat(ticketService.getTicketsForCustomer("a1")).isEmpty();
    }

    @Test
    void ratingsAndCorporateAccountsAreStampedAndScoped() {
        as(new AuthPrincipal("a1", "CUSTOMER", "org-a"));
        ratingService.submitRating("ride-1", new SubmitRatingRequest("a1", SubmitRatingRequest.RaterRole.CUSTOMER, "drv-1", 5, "ok"));
        var account = corporateService.createAccount(new CreateCorporateRequest("Acme", "GST-A", "b@acme.com", "999", null));

        assertThat(ratingService.getDriverRatingSummary("drv-1").ratingCount()).isEqualTo(1);
        assertThat(ratingService.getRatingsByCustomer("a1")).hasSize(1);
        assertThat(corporateService.getAccountDetails(account.id())).isNotNull();

        as(new AuthPrincipal("b1", "CUSTOMER", "org-b"));
        assertThat(ratingService.getDriverRatingSummary("drv-1").ratingCount()).isZero();
        assertThat(ratingService.getRatingsByCustomer("a1")).isEmpty();
        assertThat(ratingRepository.aggregateByDriverIds(List.of("drv-1"))).isEmpty();
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> corporateService.getAccountDetails(account.id())))
                .isInstanceOf(com.rider.customerservice.shared.exception.NotFoundException.class);

        as(new AuthPrincipal("internal-service", AuthPrincipal.SERVICE_ROLE, null));
        assertThat(ratingService.getDriverRatingSummary("drv-1").ratingCount()).isEqualTo(1);
    }

    @Test
    void workWithNoCallerStoresNoOrganization() {
        var created = ticketService.createTicket(new CreateSupportTicketRequest("a1", "Subject", "Message", null));
        assertThat(ticketRepository.findById(created.id())).get().extracting(SupportTicketEntity::getTenantId).isNull();
    }

    // ---- HTTP: token claim, service token header ------------------------------------------------------------------

    @Test
    void adminListGetStatsAndBlockHonourTheTokenOrganization() throws Exception {
        String orgA = token("admin-1", "SUPER_ADMIN", "org-a");

        mockMvc.perform(get(ADMIN).header("Authorization", orgA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.totalElements").value(3));
        mockMvc.perform(get(ADMIN + "/b1").header("Authorization", orgA)).andExpect(status().isNotFound());
        mockMvc.perform(get(ADMIN + "/stats").header("Authorization", orgA))
                .andExpect(jsonPath("$.total").value(3));
        mockMvc.perform(post(ADMIN + "/b1/block").header("Authorization", orgA)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
                .andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject("select status from customers where id = 'b1'", String.class))
                .isEqualTo("ACTIVE");

        mockMvc.perform(post(ADMIN + "/a1/block").header("Authorization", orgA)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"abuse\"}"))
                .andExpect(status().isOk());
        ArgumentCaptor<AdminAuditEvent> captor = ArgumentCaptor.forClass(AdminAuditEvent.class);
        verify(auditPublisher).publish(captor.capture());
        assertThat(captor.getValue().tenantId()).isEqualTo("org-a");
    }

    @Test
    void internalAdminApiHonoursTenantHeaderOnlyWithTheServiceToken() throws Exception {
        mockMvc.perform(get(INTERNAL_ADMIN).header("X-Rider-Service-Token", "test-internal-service-token")
                        .header("X-Tenant-Id", "org-b"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get(INTERNAL_ADMIN).header("X-Rider-Service-Token", "test-internal-service-token"))
                .andExpect(jsonPath("$.totalElements").value(4));
        mockMvc.perform(get(INTERNAL_ADMIN + "/a1").header("X-Rider-Service-Token", "test-internal-service-token")
                        .header("X-Tenant-Id", "org-b"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(INTERNAL_ADMIN).header("X-Tenant-Id", "org-b")).andExpect(status().isUnauthorized());
    }
}
