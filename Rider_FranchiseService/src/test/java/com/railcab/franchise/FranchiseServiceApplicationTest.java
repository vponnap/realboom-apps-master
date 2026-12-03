package com.railcab.franchise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.railcab.franchise.application.FranchiseUseCase;
import com.railcab.franchise.domain.FranchiseSettings;
import com.railcab.franchise.support.PostgresTestDatabase;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.Filter;

/** The whole application with its real wiring on a real PostgreSQL: it starts, migrates, and the two security chains let the right callers in. */
@SpringBootTest
@ActiveProfiles("test")
class FranchiseServiceApplicationTest {
    private static final String SECRET = "test-secret-test-secret-test-secret-123456";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", PostgresTestDatabase::jdbcUrl);
    }

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private FranchiseUseCase useCase;
    @Autowired
    private FranchiseSettings settings;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(com.railcab.franchise.config.CorrelationIdFilter.class), context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    private static String bearer(String role, String tenant) {
        var builder = Jwts.builder().subject("user-1").claim("roles", List.of(role)).expiration(new Date(System.currentTimeMillis() + 60_000));
        if (tenant != null) {
            builder.claim("tenantId", tenant);
        }
        return "Bearer " + builder.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    @Test
    void theApplicationStartsWithItsSettingsAndTheMigratedSchema() {
        assertThat(useCase).isNotNull();
        assertThat(settings.prefix()).isEqualTo("RBM");
        assertThat(settings.countries()).containsExactly("IN");
        assertThat(useCase.listAll("any-org")).isEmpty();
    }

    @Test
    void aRequestWithoutATokenIs401WithTheEnvelopeAndACorrelationId() throws Exception {
        mvc.perform(get("/api/v1/franchise")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.errorCode").value("UNAUTHENTICATED"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().exists("X-Correlation-ID"));
    }

    @Test
    void aSignedInUserReachesTheirOrganizationsFranchises() throws Exception {
        mvc.perform(get("/api/v1/franchise").header("Authorization", bearer("STAFF", "org-a"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.responseObject").isEmpty());
        mvc.perform(get("/api/v1/franchise/mine").header("Authorization", bearer("STAFF", "org-a"))).andExpect(status().isOk());
    }

    @Test
    void aTokenWithoutAnOrganizationIsRefusedAndNeverFallsBackToADefault() throws Exception {
        mvc.perform(get("/api/v1/franchise").header("Authorization", bearer("STAFF", null))).andExpect(status().isBadRequest());
    }

    @Test
    void theInternalLookupsNeedTheServiceTokenAndNotAUserToken() throws Exception {
        mvc.perform(get("/api/v1/franchise/internal/claims").param("tenantId", "org-a").param("userId", "u1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/franchise/internal/claims").param("tenantId", "org-a").param("userId", "u1").header("Authorization", bearer("SUPER_ADMIN", "org-a")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/franchise/internal/claims").param("tenantId", "org-a").param("userId", "u1").header("X-Rider-Service-Token", "wrong"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/franchise/internal/claims").param("tenantId", "org-a").param("userId", "u1").header("X-Rider-Service-Token", "test-service-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject").isEmpty());
        mvc.perform(get("/api/v1/franchise/internal/by-code/RBM-00001").param("tenantId", "org-a").header("X-Rider-Service-Token", "test-service-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.found").value(false));
    }

    @Test
    void theHealthEndpointIsOpen() throws Exception {
        mvc.perform(get("/api/v1/franchise/actuator/health")).andExpect(status().is2xxSuccessful());
    }

    @Test
    void thePrometheusEndpointNeedsTheServiceCredentialAndNeitherAUserTokenNorNothing() throws Exception {
        for (String path : List.of("/api/v1/franchise/actuator/prometheus", "/actuator/prometheus")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", bearer("SUPER_ADMIN", "org-a"))).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("X-Rider-Service-Token", "wrong")).andExpect(status().isUnauthorized());
            int answered = mvc.perform(get(path).header("X-Rider-Service-Token", "test-service-token")).andReturn().getResponse().getStatus();
            assertThat(answered).as("the service credential gets past security").isNotEqualTo(401).isNotEqualTo(403);
        }
    }
}
