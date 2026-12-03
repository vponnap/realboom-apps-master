package com.railcab.franchise.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.application.DriverSubscriptionPlanUseCase;
import com.railcab.franchise.application.DriverSubscriptionUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.GlobalExceptionHandler;
import com.railcab.franchise.config.security.CallerDetails;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.subscription.BlockedReason;
import com.railcab.franchise.domain.subscription.CashbackStatus;
import com.railcab.franchise.domain.subscription.ChargeStatus;
import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.SubscriptionCharge;
import com.railcab.franchise.domain.subscription.SubscriptionPeriod;
import com.railcab.franchise.domain.subscription.SubscriptionStatus;

import jakarta.validation.Validation;

/**
 * The driver subscription endpoints: the organization and the driver always come from the token, envelopes are unwrapped and
 * validated, amounts go out as {code, value}, and the internal status takes its organization from the required parameter.
 */
class DriverSubscriptionControllersTest {

    private static final LocalDate DAY = LocalDate.of(2026, 10, 31);
    private static final DriverSubscriptionPlan PLAN = new DriverSubscriptionPlan("p1", "org-a", null, "Daily", SubscriptionPeriod.DAILY,
            new BigDecimal("100.00"), "INR", new BigDecimal("50"), true, DAY, null, 3);
    private static final DriverSubscription SUB = new DriverSubscription("s1", "org-a", "drv-1", "fr-1", "p1", null, SubscriptionStatus.ACTIVE,
            true, DAY, DAY.plusDays(1), null, null, 1, Instant.EPOCH, Instant.EPOCH);
    private static final SubscriptionCharge CHARGE = new SubscriptionCharge("c1", "org-a", "s1", "drv-1", "fr-1", "p1", DAY, DAY.plusDays(1),
            new BigDecimal("100.00"), "INR", new BigDecimal("50.00"), "driver-subscription:s1:2026-10-31", ChargeStatus.CHARGED, DAY.plusDays(1),
            CashbackStatus.PENDING, null, Instant.EPOCH, Instant.EPOCH);

    private final DriverSubscriptionPlanUseCase plans = mock(DriverSubscriptionPlanUseCase.class);
    private final DriverSubscriptionUseCase subscriptions = mock(DriverSubscriptionUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        signIn("drv-1");
        CommonRequestMapper mapper = new CommonRequestMapper(new ObjectMapper().findAndRegisterModules(),
                Validation.buildDefaultValidatorFactory().getValidator());
        mvc = MockMvcBuilders.standaloneSetup(new DriverSubscriptionPlanController(plans, mapper),
                        new DriverSubscriptionAdminController(subscriptions), new DriverSelfSubscriptionController(subscriptions, mapper),
                        new InternalDriverSubscriptionController(subscriptions))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private static void signIn(String user) {
        var auth = new UsernamePasswordAuthenticationToken(user, null, List.of());
        auth.setDetails(new CallerDetails("org-a", false));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static DriverSubscriptionUseCase.Overview overview() {
        return new DriverSubscriptionUseCase.Overview(new DriverSubscriptionUseCase.Status(true, true, Instant.parse("2026-10-31T18:30:00Z"), null),
                SUB, PLAN, null, CHARGE);
    }

    @Test
    void adminsListAndAddPlansOfTheirOrganization() throws Exception {
        when(plans.list("org-a", "fr-1", true)).thenReturn(List.of(PLAN));
        when(plans.create(eq("org-a"), eq("drv-1"), any())).thenReturn(PLAN);

        mvc.perform(get("/api/v1/franchise/driver-subscription-plans").param("franchiseId", "fr-1").param("includeInactive", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject[0].price.code").value("INR"))
                .andExpect(jsonPath("$.responseObject[0].price.value").value(100.00))
                .andExpect(jsonPath("$.responseObject[0].period").value("DAILY"));
        mvc.perform(post("/api/v1/franchise/driver-subscription-plans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestObject\":{\"name\":\"Daily\",\"period\":\"DAILY\",\"price\":{\"code\":\"INR\",\"value\":100},\"cashbackPercent\":50}}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.responseObject.id").value("p1"));

        ArgumentCaptor<DriverSubscriptionPlanUseCase.Command> command = ArgumentCaptor.forClass(DriverSubscriptionPlanUseCase.Command.class);
        verify(plans).create(eq("org-a"), eq("drv-1"), command.capture());
        assertThat(command.getValue().price()).isEqualByComparingTo("100");
        assertThat(command.getValue().currency()).isEqualTo("INR");
        assertThat(command.getValue().period()).isEqualTo(SubscriptionPeriod.DAILY);
    }

    @Test
    void aPlanChangeCarriesItsVersionAndAStaleOneIs409() throws Exception {
        when(plans.update(eq("org-a"), eq("drv-1"), eq("p1"), any())).thenThrow(FranchiseException.conflict("stale"));

        mvc.perform(put("/api/v1/franchise/driver-subscription-plans/p1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestObject\":{\"name\":\"Daily\",\"price\":{\"code\":\"INR\",\"value\":120},\"version\":3}}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("CONFLICT"));
        ArgumentCaptor<DriverSubscriptionPlanUseCase.Command> command = ArgumentCaptor.forClass(DriverSubscriptionPlanUseCase.Command.class);
        verify(plans).update(eq("org-a"), eq("drv-1"), eq("p1"), command.capture());
        assertThat(command.getValue().version()).isEqualTo(3L);
    }

    @Test
    void anInvalidPlanRequestIsRefusedBeforeTheUseCase() throws Exception {
        mvc.perform(post("/api/v1/franchise/driver-subscription-plans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestObject\":{\"name\":\"Daily\",\"period\":\"DAILY\",\"price\":{\"code\":\"INR\",\"value\":100},\"cashbackPercent\":150}}"))
                .andExpect(status().isBadRequest());
        verify(plans, never()).create(any(), any(), any());
    }

    @Test
    void adminsListSubscriptionsWithTheirPlansAndOneSubscriptionsCharges() throws Exception {
        when(subscriptions.list(eq("org-a"), eq(SubscriptionStatus.ACTIVE), eq("fr-1"), eq(null), any()))
                .thenReturn(new Paging.Result<>(List.of(SUB), 0, 20, 1));
        when(subscriptions.plansById("org-a", List.of("p1"))).thenReturn(Map.of("p1", PLAN));
        when(subscriptions.charges(eq("org-a"), eq("s1"), any())).thenReturn(new Paging.Result<>(List.of(CHARGE), 0, 20, 1));

        mvc.perform(get("/api/v1/franchise/driver-subscriptions").param("status", "ACTIVE").param("franchiseId", "fr-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.total").value(1))
                .andExpect(jsonPath("$.responseObject.items[0].planName").value("Daily"))
                .andExpect(jsonPath("$.responseObject.items[0].price.value").value(100.00))
                .andExpect(jsonPath("$.responseObject.items[0].status").value("ACTIVE"));
        mvc.perform(get("/api/v1/franchise/driver-subscriptions/s1/charges"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].cashbackAmount.value").value(50.00))
                .andExpect(jsonPath("$.responseObject.items[0].cashbackStatus").value("PENDING"));
    }

    @Test
    void aSubscriptionWhosePlanIsUnknownIsListedWithoutPlanDetails() throws Exception {
        when(subscriptions.list(eq("org-a"), eq(null), eq(null), eq(null), any())).thenReturn(new Paging.Result<>(List.of(SUB), 0, 20, 1));
        when(subscriptions.plansById("org-a", List.of("p1"))).thenReturn(Map.of());

        mvc.perform(get("/api/v1/franchise/driver-subscriptions")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].planName").doesNotExist());
    }

    @Test
    void theDriverSeesSubscribesAndSwitchesAutoRenewForThemselvesOnly() throws Exception {
        when(subscriptions.overview("org-a", "drv-1")).thenReturn(overview());
        when(subscriptions.plansFor("org-a", "drv-1")).thenReturn(List.of(PLAN));
        when(subscriptions.subscribe("org-a", "drv-1", "p1")).thenReturn(overview());
        when(subscriptions.setAutoRenew("org-a", "drv-1", false)).thenReturn(overview());
        when(subscriptions.history(eq("org-a"), eq("drv-1"), any())).thenReturn(new Paging.Result<>(List.of(CHARGE), 0, 20, 1));

        mvc.perform(get("/api/v1/franchise/drivers/me/subscription")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.required").value(true))
                .andExpect(jsonPath("$.responseObject.active").value(true))
                .andExpect(jsonPath("$.responseObject.subscription.id").value("s1"))
                .andExpect(jsonPath("$.responseObject.plan.name").value("Daily"))
                .andExpect(jsonPath("$.responseObject.lastCharge.status").value("CHARGED"));
        mvc.perform(get("/api/v1/franchise/drivers/me/subscription/plans")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject[0].cashbackPercent").value(50));
        mvc.perform(post("/api/v1/franchise/drivers/me/subscription").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"planId\":\"p1\"}}")).andExpect(status().isOk());
        mvc.perform(put("/api/v1/franchise/drivers/me/subscription/auto-renew").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"autoRenew\":false}}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/franchise/drivers/me/subscription/history")).andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.items[0].periodStart").exists());

        verify(subscriptions).subscribe("org-a", "drv-1", "p1");
        verify(subscriptions).setAutoRenew("org-a", "drv-1", false);
    }

    @Test
    void aSubscribeWithoutAPlanIsRefused() throws Exception {
        mvc.perform(post("/api/v1/franchise/drivers/me/subscription").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"planId\":\"\"}}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/franchise/drivers/me/subscription/auto-renew").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{}}")).andExpect(status().isBadRequest());
        verify(subscriptions, never()).subscribe(any(), any(), any());
    }

    @Test
    void aCallerWithNoOrganizationOrNoUserIsRefused() throws Exception {
        var auth = new UsernamePasswordAuthenticationToken("drv-1", null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
        mvc.perform(get("/api/v1/franchise/drivers/me/subscription")).andExpect(status().isBadRequest());

        signIn(" ");
        mvc.perform(get("/api/v1/franchise/drivers/me/subscription")).andExpect(status().isForbidden());
    }

    @Test
    void theInternalStatusTakesTheOrganizationFromItsParameter() throws Exception {
        SecurityContextHolder.clearContext();
        when(subscriptions.status("org-b", "drv-9")).thenReturn(new DriverSubscriptionUseCase.Status(true, false, null,
                BlockedReason.DUES_LIMIT));
        when(subscriptions.status("org-b", "drv-8")).thenReturn(new DriverSubscriptionUseCase.Status(false, true,
                Instant.parse("2026-10-31T18:30:00Z"), null));

        mvc.perform(get("/api/v1/franchise/internal/drivers/drv-9/subscription-status").param("tenantId", "org-b"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.required").value(true))
                .andExpect(jsonPath("$.responseObject.active").value(false))
                .andExpect(jsonPath("$.responseObject.blockedReason").value("DUES_LIMIT"));
        mvc.perform(get("/api/v1/franchise/internal/drivers/drv-8/subscription-status").param("tenantId", "org-b"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.blockedReason").doesNotExist());
        mvc.perform(get("/api/v1/franchise/internal/drivers/drv-9/subscription-status")).andExpect(status().isBadRequest());
    }
}
