package com.rider.onboardingservice.readiness;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.exception.GlobalExceptionHandler;
import com.rider.onboardingservice.readiness.adapter.in.InternalReadinessController;
import com.rider.onboardingservice.readiness.application.OnboardingReadinessService;
import com.rider.onboardingservice.repository.OnboardingSchemaRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.security.JwtAuthFilter;
import com.rider.onboardingservice.security.JwtProperties;
import com.rider.onboardingservice.security.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HTTP contract of GET /api/v1/internal/readiness: service identity only, 400 on blank params, the report shape. */
class InternalReadinessControllerTest {

    private static final String PATH = "/api/v1/internal/readiness";
    private static final String SECRET = "0123456789abcdef0123456789abcdef-secret";

    private OnboardingTypeRepository types;
    private OnboardingSchemaRepository schemas;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        types = mock(OnboardingTypeRepository.class);
        schemas = mock(OnboardingSchemaRepository.class);
        when(schemas.findByTypeCodeAndStatus(anyString(), any())).thenReturn(Optional.empty());
        OnboardingReadinessService service = new OnboardingReadinessService(types, schemas,
                (key, tenant) -> true, Clock.fixed(Instant.parse("2026-10-26T10:15:30Z"), ZoneOffset.UTC), Duration.ofSeconds(2));
        JwtAuthFilter filter = new JwtAuthFilter(new JwtService(new JwtProperties(SECRET, 5)),
                new ObjectMapper().findAndRegisterModules());
        mvc = MockMvcBuilders.standaloneSetup(new InternalReadinessController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(filter)
                .build();
    }

    private static String token(String role) {
        return "Bearer " + Jwts.builder().subject("rider-uam").claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private static MockHttpServletRequestBuilder request(String query) {
        return get(PATH + query).servletPath(PATH);
    }

    @Test
    void withoutATokenItIs401AndNothingIsRead() throws Exception {
        mvc.perform(request("?applicationCode=BESTRIDE_RIDER_APP&tenantId=org-a"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(false));
        verifyNoInteractions(types, schemas);
    }

    @Test
    void aPersonsTokenIsRefused() throws Exception {
        mvc.perform(request("?applicationCode=BESTRIDE_RIDER_APP&tenantId=org-a").header("Authorization", token("ADMIN")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(types, schemas);
    }

    @Test
    void blankOrMissingParamsAre400InTheStandardEnvelope() throws Exception {
        mvc.perform(request("").param("applicationCode", " ").param("tenantId", "org-a")
                        .header("Authorization", token("SERVICE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.message").value("applicationCode and tenantId are required."));
        mvc.perform(request("?applicationCode=BESTRIDE_RIDER_APP").header("Authorization", token("SERVICE")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(types, schemas);
    }

    @Test
    void theServiceGetsTheReportInTheContractShape() throws Exception {
        OnboardingTypeEntity customer = new OnboardingTypeEntity();
        customer.setCode("CUSTOMER");
        customer.setActive(true);
        customer.setRequiresReview(false);
        when(types.findAll()).thenReturn(List.of(customer));

        mvc.perform(request("?applicationCode=BESTRIDE_RIDER_APP&tenantId=org-a").header("Authorization", token("SERVICE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data.service").value("onboarding"))
                .andExpect(jsonPath("$.data.applicationCode").value("BESTRIDE_RIDER_APP"))
                .andExpect(jsonPath("$.data.tenantId").value("org-a"))
                .andExpect(jsonPath("$.data.evaluatedAt").value("2026-10-26T10:15:30Z"))
                .andExpect(jsonPath("$.data.checks", hasSize(3)))
                .andExpect(jsonPath("$.data.checks[0].id").value("ONBOARDING_TYPE_ACTIVE"))
                .andExpect(jsonPath("$.data.checks[0].status").value("PASS"))
                .andExpect(jsonPath("$.data.checks[0].messageKey").value("readiness.onboarding.typeActive.pass"))
                .andExpect(jsonPath("$.data.checks[0].params.activeTypes").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.checks[0].fixPath").doesNotExist())
                .andExpect(jsonPath("$.data.checks[1].id").value("ONBOARDING_SCHEMA_PUBLISHED"))
                .andExpect(jsonPath("$.data.checks[1].status").value("FAIL"))
                .andExpect(jsonPath("$.data.checks[1].params.missingTypes").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.checks[1].fixPath").value("/onboarding-forms?application=BESTRIDE_RIDER_APP"))
                .andExpect(jsonPath("$.data.checks[2].status").value("NOT_APPLICABLE"));
        verify(types, org.mockito.Mockito.atLeastOnce()).findAll();
        verifyNoMoreInteractions(types);
    }
}
