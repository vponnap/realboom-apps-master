package com.rider.admin.ridedispute.adapter.in.web;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.admin.ridedispute.application.RideDisputeService;
import com.rider.admin.ridedispute.domain.DisputeResolution;
import com.rider.admin.ridedispute.domain.DisputeStatus;
import com.rider.admin.ridedispute.domain.DisputedRide;
import com.rider.admin.ridedispute.domain.DisputedRidePage;
import com.rider.admin.shared.config.RateLimiterBeansConfig;
import com.rider.admin.shared.config.SecurityConfig;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.JwtTokenService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The dispute facade behind the real security chain: envelope, parameters, actor from the token, validation, errors. */
@WebMvcTest(controllers = RideDisputeController.class)
@Import({SecurityConfig.class, JwtTokenService.class, RateLimiterBeansConfig.class})
@TestPropertySource(properties = {
        "jwt.secret=" + RideDisputeControllerTest.SECRET,
        "app.rate-limit.enabled=false"
})
class RideDisputeControllerTest {

    static final String SECRET = "test-only-ride-dispute-jwt-secret-32-chars-min";
    private static final Instant T = Instant.parse("2026-11-08T09:30:00Z");

    @Autowired
    private MockMvc mvc;

    @MockBean
    private RideDisputeService disputes;

    private static String bearer(String subject) {
        return "Bearer " + Jwts.builder().setSubject(subject)
                .claim("role", "OPS_ADMIN")
                .claim("roles", List.of("OPS_ADMIN"))
                .claim("tenantId", "org-a")
                .setExpiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    private static DisputedRide ride(String disputeStatus, BigDecimal finalFare) {
        return new DisputedRide("r1", "RIDE_COMPLETED", "BLR", "AUTO", "c1", "d1", "A", "B", 12.9, 77.5, 12.95, 77.6,
                12.92, 77.55, new BigDecimal("180.00"), finalFare, new BigDecimal("6.00"), "INR", "CASH", "PENDING",
                disputeStatus, "EARLY_DROP_TIMEOUT", T, null, null, null, T, T, T, T, T);
    }

    @Test
    void listsTheQueueInTheEnvelopeWithTheGivenFilter() throws Exception {
        when(disputes.list(DisputeStatus.RESOLVED_ADJUSTED, 2, 50))
                .thenReturn(new DisputedRidePage(List.of(ride("RESOLVED_ADJUSTED", new BigDecimal("150.00"))), 101, 3, 2, 50));

        mvc.perform(get("/api/v1/admin/rides/disputes?status=RESOLVED_ADJUSTED&page=2&size=50")
                        .header(HttpHeaders.AUTHORIZATION, bearer("admin-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data.content[0].id").value("r1"))
                .andExpect(jsonPath("$.data.content[0].disputeReason").value("EARLY_DROP_TIMEOUT"))
                .andExpect(jsonPath("$.data.content[0].finalFare.code").value("INR"))
                .andExpect(jsonPath("$.data.content[0].finalFare.value").value(150.00))
                .andExpect(jsonPath("$.data.content[0].disputeOpenedAt").value("2026-11-08T09:30:00Z"))
                .andExpect(jsonPath("$.data.totalElements").value(101))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.size").value(50));
    }

    @Test
    void listWithoutParametersPassesNoStatusAndTheDefaultPage() throws Exception {
        when(disputes.list(isNull(), eq(0), eq(20))).thenReturn(new DisputedRidePage(List.of(), 0, 0, 0, 20));

        mvc.perform(get("/api/v1/admin/rides/disputes").header(HttpHeaders.AUTHORIZATION, bearer("admin-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isEmpty());
        verify(disputes).list(null, 0, 20);
    }

    @Test
    void anUnknownStatusIs400AndNeverReachesTheService() throws Exception {
        mvc.perform(get("/api/v1/admin/rides/disputes?status=CLOSED").header(HttpHeaders.AUTHORIZATION, bearer("admin-1")))
                .andExpect(status().isBadRequest());
        verify(disputes, never()).list(any(), anyInt(), anyInt());
    }

    @Test
    void resolvesWithTheActorFromTheToken() throws Exception {
        when(disputes.resolve("r1", DisputeResolution.ADJUST, new BigDecimal("150.50"), "INR", "Customer agreed", "admin-7"))
                .thenReturn(ride("RESOLVED_ADJUSTED", new BigDecimal("150.50")));

        mvc.perform(patch("/api/v1/admin/rides/disputes/r1").header(HttpHeaders.AUTHORIZATION, bearer("admin-7"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolution\":\"ADJUST\",\"finalFare\":150.50,\"note\":\"Customer agreed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.disputeStatus").value("RESOLVED_ADJUSTED"));
        verify(disputes).resolve("r1", DisputeResolution.ADJUST, new BigDecimal("150.50"), "INR", "Customer agreed", "admin-7");
    }

    @Test
    void invalidBodiesAre400WithValidationError() throws Exception {
        for (String body : List.of(
                "{\"resolution\":\"ADJUST\",\"note\":\"no fare\"}",
                "{\"resolution\":\"ADJUST\",\"finalFare\":-1,\"note\":\"negative\"}",
                "{\"resolution\":\"ACCEPT\",\"note\":\" \"}",
                "{\"resolution\":\"ACCEPT\",\"note\":\"" + "x".repeat(501) + "\"}",
                "{\"note\":\"no resolution\"}")) {
            mvc.perform(patch("/api/v1/admin/rides/disputes/r1").header(HttpHeaders.AUTHORIZATION, bearer("admin-1"))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        }
        mvc.perform(patch("/api/v1/admin/rides/disputes/r1").header(HttpHeaders.AUTHORIZATION, bearer("admin-1"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"resolution\":\"PAY_DOUBLE\",\"note\":\"x\"}"))
                .andExpect(status().isBadRequest());
        verify(disputes, never()).resolve(any(), any(), any(), any(), any(), any());
    }

    @Test
    void refundWithoutFareIsAccepted() throws Exception {
        when(disputes.resolve(eq("r1"), eq(DisputeResolution.REFUND), isNull(), isNull(), eq("Waived"), eq("admin-1")))
                .thenReturn(ride("RESOLVED_REFUNDED", BigDecimal.ZERO));

        mvc.perform(patch("/api/v1/admin/rides/disputes/r1").header(HttpHeaders.AUTHORIZATION, bearer("admin-1"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"resolution\":\"REFUND\",\"note\":\"Waived\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.disputeStatus").value("RESOLVED_REFUNDED"));
    }

    @Test
    void rideServiceOutagesAndRefusalsKeepTheirStatus() throws Exception {
        when(disputes.list(any(), anyInt(), anyInt())).thenThrow(
                new riderException("RideService is temporarily unavailable", HttpStatus.SERVICE_UNAVAILABLE));
        when(disputes.resolve(any(), any(), any(), any(), any(), any())).thenThrow(
                new DownstreamUnavailableException("ride", DownstreamUnavailableException.Reason.CIRCUIT_OPEN, null));

        mvc.perform(get("/api/v1/admin/rides/disputes").header(HttpHeaders.AUTHORIZATION, bearer("admin-1")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(false));
        mvc.perform(patch("/api/v1/admin/rides/disputes/r1").header(HttpHeaders.AUTHORIZATION, bearer("admin-1"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"resolution\":\"ACCEPT\",\"note\":\"ok\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("SERVICE_UNAVAILABLE"));
    }

    @Test
    void noTokenIsRejected() throws Exception {
        mvc.perform(get("/api/v1/admin/rides/disputes")).andExpect(status().isForbidden());
        verify(disputes, never()).list(any(), anyInt(), anyInt());
    }
}
