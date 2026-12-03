package com.rider.admin.support.controller;

import com.rider.admin.shared.config.RateLimiterBeansConfig;
import com.rider.admin.shared.config.SecurityConfig;
import com.rider.admin.shared.security.JwtTokenService;
import com.rider.admin.support.dto.HelpdeskMessageResponse;
import com.rider.admin.support.dto.HelpdeskTicketCreateRequest;
import com.rider.admin.support.dto.HelpdeskTicketPage;
import com.rider.admin.support.dto.HelpdeskTicketResponse;
import com.rider.admin.support.model.RequesterType;
import com.rider.admin.support.service.HelpdeskRequester;
import com.rider.admin.support.service.HelpdeskService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The real security chain and JWT filter in front of the help desk: UAM customer and driver tokens are accepted on
 * {@code /api/v1/helpdesk/**} and become the requester; staff tokens, bad tokens and no token are refused. Also pins
 * the JSON the apps unwrap ({@code {status, data, ...}}).
 */
@WebMvcTest(controllers = HelpdeskController.class)
@Import({SecurityConfig.class, JwtTokenService.class, RateLimiterBeansConfig.class})
@TestPropertySource(properties = {
        "jwt.secret=" + HelpdeskControllerSecurityTest.SECRET,
        "app.rate-limit.enabled=false"
})
class HelpdeskControllerSecurityTest {

    static final String SECRET = "test-only-helpdesk-jwt-secret-at-least-32-chars";
    private static final Instant T = Instant.parse("2026-11-04T10:00:00Z");
    private static final HelpdeskTicketResponse TICKET = new HelpdeskTicketResponse(
            "t1", "Lost phone", "RIDE", "OPEN", "ride-9", T, T, T, false);

    @Autowired
    private MockMvc mvc;

    @MockBean
    private HelpdeskService helpdesk;

    private static String token(String secret, String subject, String tenant, String... roles) {
        var builder = Jwts.builder().setSubject(subject)
                .claim("role", roles[0])
                .claim("roles", List.of(roles))
                .claim("fullName", "Asha K")
                .setExpiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)));
        if (tenant != null) {
            builder.claim("tenantId", tenant);
        }
        return "Bearer " + builder.compact();
    }

    private static String bearer(String subject, String... roles) {
        return token(SECRET, subject, "org-a", roles);
    }

    private static final String CREATE_BODY =
            "{\"subject\":\"Lost phone\",\"category\":\"RIDE\",\"message\":\"Left it in the cab\",\"rideId\":\"ride-9\"}";

    @Test
    void customerTokenCreatesATicketAsCustomerOfTheTokenOrganization() throws Exception {
        when(helpdesk.create(any(), any())).thenReturn(TICKET);

        mvc.perform(post("/api/v1/helpdesk/tickets").header(HttpHeaders.AUTHORIZATION, bearer("cust-1", "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data.id").value("t1"))
                .andExpect(jsonPath("$.data.category").value("RIDE"))
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andExpect(jsonPath("$.data.rideId").value("ride-9"))
                .andExpect(jsonPath("$.data.createdAt").value("2026-11-04T10:00:00Z"))
                .andExpect(jsonPath("$.data.unreadForRequester").value(false))
                .andExpect(jsonPath("$.timestamp").exists());

        ArgumentCaptor<HelpdeskRequester> who = ArgumentCaptor.forClass(HelpdeskRequester.class);
        ArgumentCaptor<HelpdeskTicketCreateRequest> body = ArgumentCaptor.forClass(HelpdeskTicketCreateRequest.class);
        verify(helpdesk).create(who.capture(), body.capture());
        assertThat(who.getValue()).isEqualTo(new HelpdeskRequester("cust-1", RequesterType.CUSTOMER, "org-a", "Asha K"));
        assertThat(body.getValue().rideId()).isEqualTo("ride-9");
    }

    @Test
    void driverTokenListsOwnTicketsAsDriver() throws Exception {
        when(helpdesk.list(any(), anyInt(), anyInt())).thenReturn(new HelpdeskTicketPage(List.of(TICKET), 1, 50, 51));

        mvc.perform(get("/api/v1/helpdesk/tickets?page=1&size=100").header(HttpHeaders.AUTHORIZATION, bearer("drv-1", "DRIVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(true))
                .andExpect(jsonPath("$.data.items[0].id").value("t1"))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(50))
                .andExpect(jsonPath("$.data.total").value(51));

        ArgumentCaptor<HelpdeskRequester> who = ArgumentCaptor.forClass(HelpdeskRequester.class);
        verify(helpdesk).list(who.capture(), eq(1), eq(100));
        assertThat(who.getValue().type()).isEqualTo(RequesterType.DRIVER);
    }

    @Test
    void readThreadAndReplyEndpoints() throws Exception {
        when(helpdesk.get(any(), eq("t1"))).thenReturn(TICKET);
        when(helpdesk.messages(any(), eq("t1"))).thenReturn(List.of(new HelpdeskMessageResponse("m1", "SUPPORT", "Support", "Hi", T)));
        when(helpdesk.reply(any(), eq("t1"), eq("thanks"))).thenReturn(new HelpdeskMessageResponse("m2", "REQUESTER", "Asha K", "thanks", T));
        String auth = bearer("cust-1", "CUSTOMER");

        mvc.perform(get("/api/v1/helpdesk/tickets/t1").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.subject").value("Lost phone"));
        mvc.perform(get("/api/v1/helpdesk/tickets/t1/messages").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].sender").value("SUPPORT"))
                .andExpect(jsonPath("$.data[0].senderName").value("Support"))
                .andExpect(jsonPath("$.data[0].body").value("Hi"))
                .andExpect(jsonPath("$.data[0].createdAt").value("2026-11-04T10:00:00Z"));
        mvc.perform(post("/api/v1/helpdesk/tickets/t1/messages").header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"thanks\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value("m2"))
                .andExpect(jsonPath("$.data.sender").value("REQUESTER"));
    }

    @Test
    void serviceErrorsKeepTheEnvelopeAndErrorCode() throws Exception {
        when(helpdesk.reply(any(), eq("t1"), any())).thenThrow(new com.rider.admin.shared.exception.riderException(
                "closed", org.springframework.http.HttpStatus.CONFLICT, "TICKET_CLOSED"));
        when(helpdesk.get(any(), eq("nope"))).thenThrow(com.rider.admin.shared.exception.riderException.notFound("Support ticket"));
        String auth = bearer("cust-1", "CUSTOMER");

        mvc.perform(post("/api/v1/helpdesk/tickets/t1/messages").header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"hello\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(false))
                .andExpect(jsonPath("$.errorCode").value("TICKET_CLOSED"));
        mvc.perform(get("/api/v1/helpdesk/tickets/nope").header(HttpHeaders.AUTHORIZATION, auth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
    }

    @Test
    void invalidBodiesAre400() throws Exception {
        String auth = bearer("cust-1", "CUSTOMER");
        for (String body : List.of(
                "{\"subject\":\"s\",\"category\":\"LOST\",\"message\":\"m\"}",
                "{\"subject\":\" \",\"category\":\"RIDE\",\"message\":\"m\"}",
                "{\"subject\":\"s\",\"category\":\"RIDE\",\"message\":\"" + "x".repeat(2001) + "\"}")) {
            mvc.perform(post("/api/v1/helpdesk/tickets").header(HttpHeaders.AUTHORIZATION, auth)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        }
        mvc.perform(post("/api/v1/helpdesk/tickets/t1/messages").header(HttpHeaders.AUTHORIZATION, auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"\"}"))
                .andExpect(status().isBadRequest());
        verify(helpdesk, never()).create(any(), any());
        verify(helpdesk, never()).reply(any(), any(), any());
    }

    @Test
    void staffTokensAndTokensWithoutOrganizationAre403() throws Exception {
        mvc.perform(get("/api/v1/helpdesk/tickets").header(HttpHeaders.AUTHORIZATION, bearer("admin-1", "SUPER_ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("HELPDESK_REQUESTER_NOT_ALLOWED"));
        mvc.perform(get("/api/v1/helpdesk/tickets").header(HttpHeaders.AUTHORIZATION, token(SECRET, "cust-1", null, "CUSTOMER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("HELPDESK_REQUESTER_NOT_ALLOWED"));
        verify(helpdesk, never()).list(any(), anyInt(), anyInt());
    }

    @Test
    void noTokenOrAForgedTokenIsRejectedByTheChain() throws Exception {
        mvc.perform(get("/api/v1/helpdesk/tickets")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/helpdesk/tickets").header(HttpHeaders.AUTHORIZATION,
                        token("another-secret-that-is-also-32-characters-long", "cust-1", "org-a", "CUSTOMER")))
                .andExpect(status().isForbidden());
        verify(helpdesk, never()).list(any(), anyInt(), anyInt());
    }
}
