package com.rider.customerservice.admin;

import com.rider.customerservice.admin.audit.AdminAuditEvent;
import com.rider.customerservice.admin.audit.AdminAuditPublisher;
import com.rider.customerservice.customer.entity.AccountStatus;
import com.rider.customerservice.customer.entity.CustomerEntity;
import com.rider.customerservice.customer.repository.CustomerRepository;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** MockMvc + H2 coverage of the browser-facing /api/v1/customer/admin/customers endpoints. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminCustomerControllerIntegrationTest {

    private static final String BASE = "/api/v1/customer/admin/customers";
    private static final String SECRET = "test-secret-key-for-customer-service-min-32-chars-long";
    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 1, 1, 10, 0);

    @Autowired private MockMvc mockMvc;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockBean private AdminAuditPublisher auditPublisher;

    @BeforeEach
    void setUp() {
        clean();
    }

    @AfterEach
    void tearDown() {
        clean();
    }

    private void clean() {
        jdbcTemplate.update("delete from customer_fcm_tokens");
        jdbcTemplate.update("delete from customer_ride_preferences");
        jdbcTemplate.update("delete from customers");
    }

    private static String token(String userId, String role) {
        return "Bearer " + Jwts.builder().subject(userId).claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private void customer(String id, String name, AccountStatus status, LocalDateTime createdAt) {
        customerRepository.save(CustomerEntity.builder().id(id).name(name).phoneNumber("+88017" + id)
                .email(id + "@example.com").city("Dhaka").status(status).createdAt(createdAt).updatedAt(createdAt)
                .build());
    }

    @Test
    void requiresAuthenticationAndRejectsEndUserRoles() throws Exception {
        customer("c1", "Asha", AccountStatus.ACTIVE, CREATED);
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE).header("Authorization", token("c1", "CUSTOMER"))).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/c1").header("Authorization", token("d1", "DRIVER"))).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/c1/block").header("Authorization", token("c1", "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}")).andExpect(status().isForbidden());
        verify(auditPublisher, never()).publish(any());
    }

    @Test
    void statsCountAccountsByStatusAndAreForStaffOnly() throws Exception {
        customer("a1", "Asha", AccountStatus.ACTIVE, CREATED);
        customer("a2", "Ben", AccountStatus.ACTIVE, CREATED);
        customer("s1", "Cy", AccountStatus.SUSPENDED, CREATED);
        customer("b1", "Di", AccountStatus.BANNED, CREATED);
        String staff = token("admin-1", "SUPER_ADMIN");

        mockMvc.perform(get(BASE + "/stats").header("Authorization", staff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.active").value(2))
                .andExpect(jsonPath("$.suspended").value(1))
                .andExpect(jsonPath("$.banned").value(1))
                .andExpect(jsonPath("$.monthly", hasSize(6)));
        mockMvc.perform(get(BASE + "/stats").param("months", "2").header("Authorization", staff))
                .andExpect(jsonPath("$.monthly", hasSize(2)));

        mockMvc.perform(get(BASE + "/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE + "/stats").header("Authorization", token("a1", "CUSTOMER"))).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/stats").header("Authorization", token("d1", "DRIVER"))).andExpect(status().isForbidden());
    }

    @Test
    void listIsPagedNewestFirstSearchableAndCapped() throws Exception {
        IntStream.range(0, 5).forEach(i -> customer("c" + i, i == 3 ? "Zara Khan" : "User" + i,
                AccountStatus.ACTIVE, CREATED.minusDays(i)));
        customer("s1", "Blocked One", AccountStatus.SUSPENDED, CREATED.minusDays(10));
        String auth = token("admin-1", "SUPER_ADMIN");

        mockMvc.perform(get(BASE).param("size", "2").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].id").value("c0"))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.pageSize").value(2));
        mockMvc.perform(get(BASE).param("search", "zara").header("Authorization", auth))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value("c3"));
        mockMvc.perform(get(BASE).param("status", "SUSPENDED").header("Authorization", auth))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value("s1"));
        mockMvc.perform(get(BASE).param("size", "100000").header("Authorization", auth))
                .andExpect(jsonPath("$.pageSize").value(100));
        mockMvc.perform(get(BASE).param("status", "NOPE").header("Authorization", auth))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getReturnsDetailOr404() throws Exception {
        customer("c1", "Asha", AccountStatus.ACTIVE, CREATED);
        String auth = token("admin-1", "SUPER_ADMIN");
        mockMvc.perform(get(BASE + "/c1").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Asha"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mockMvc.perform(get(BASE + "/missing").header("Authorization", auth)).andExpect(status().isNotFound());
    }

    @Test
    void blockRequiresReasonThenSuspendsAndAuditsBeforeAfter() throws Exception {
        customer("c1", "Asha", AccountStatus.ACTIVE, CREATED);
        String auth = token("admin-7", "SUPER_ADMIN");

        mockMvc.perform(post(BASE + "/c1/block").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"  \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(BASE + "/c1/block").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"until\":\"2020-01-01T00:00:00Z\",\"reason\":\"r\"}"))
                .andExpect(status().isBadRequest());
        verify(auditPublisher, never()).publish(any());

        mockMvc.perform(post(BASE + "/c1/block").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Abusive behaviour\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.suspensionReason").value("Abusive behaviour"))
                .andExpect(jsonPath("$.suspendedBy").value("admin-7"));

        ArgumentCaptor<AdminAuditEvent> captor = ArgumentCaptor.forClass(AdminAuditEvent.class);
        verify(auditPublisher).publish(captor.capture());
        AdminAuditEvent event = captor.getValue();
        assertThat(event.action()).isEqualTo(AdminCustomerConstants.ACTION_BLOCK);
        assertThat(event.actorUserId()).isEqualTo("admin-7");
        assertThat(event.entityId()).isEqualTo("c1");
        assertThat(event.pathTemplate()).isEqualTo(AdminCustomerConstants.BLOCK_AUDIT_PATH);
        assertThat(event.details()).containsEntry("beforeStatus", "ACTIVE").containsEntry("afterStatus", "SUSPENDED")
                .containsEntry("reason", "Abusive behaviour");
    }

    @Test
    void unblockReactivatesAndAudits() throws Exception {
        customer("c1", "Asha", AccountStatus.SUSPENDED, CREATED);
        String auth = token("admin-7", "SUPER_ADMIN");

        mockMvc.perform(post(BASE + "/c1/unblock").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mockMvc.perform(post(BASE + "/c1/unblock").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Appeal accepted\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.suspensionReason").doesNotExist());

        ArgumentCaptor<AdminAuditEvent> captor = ArgumentCaptor.forClass(AdminAuditEvent.class);
        verify(auditPublisher).publish(captor.capture());
        assertThat(captor.getValue().action()).isEqualTo(AdminCustomerConstants.ACTION_UNBLOCK);
        assertThat(captor.getValue().details()).containsEntry("beforeStatus", "SUSPENDED")
                .containsEntry("afterStatus", "ACTIVE");
        mockMvc.perform(post(BASE + "/missing/unblock").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"r\"}")).andExpect(status().isNotFound());
    }
}
