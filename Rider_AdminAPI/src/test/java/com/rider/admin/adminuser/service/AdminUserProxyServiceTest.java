package com.rider.admin.adminuser.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.adminuser.dto.AdminUserRecord;
import com.rider.admin.adminuser.dto.AdminUserUpsertRequest;
import com.rider.admin.adminuser.model.AdminUserOverlay;
import com.rider.admin.adminuser.repository.AdminUserOverlayRepository;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.integration.uam.UamServiceTokenProvider;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.testsupport.StubWebClient;
import com.rider.admin.testsupport.StubWebClient.Reply;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Admin-user CRUD is a thin proxy over UAM plus a local permissions overlay. */
class AdminUserProxyServiceTest {

    private static final AuthContext ADMIN = new AuthContext("a-1", "SUPER_ADMIN");
    private static final String USER = "{\"success\":true,\"responseObject\":{\"id\":\"u-1\",\"userName\":\"asha\","
            + "\"fullName\":{\"firstName\":\"Asha\",\"middleName\":\"\",\"lastName\":\"Rao\"},\"email\":\"a@b.c\","
            + "\"roles\":[\"ADMIN\"],\"active\":true,\"status\":\"ACTIVE\","
            + "\"phoneNumber\":{\"countryCode\":\"+91\",\"number\":\"9876543210\"},"
            + "\"audit\":{\"createdAt\":\"2026-06-01T10:00:00\"}}}";

    private AdminUserOverlayRepository overlays;
    private AuditService audit;
    private UamServiceTokenProvider tokens;

    @BeforeEach
    void setUp() {
        overlays = mock(AdminUserOverlayRepository.class);
        audit = mock(AuditService.class);
        tokens = mock(UamServiceTokenProvider.class);
        when(tokens.mintServiceToken()).thenReturn("tok");
        when(overlays.findByIdOrDefault(any())).thenAnswer(i -> {
            AdminUserOverlay o = new AdminUserOverlay();
            o.setId(i.getArgument(0));
            return o;
        });
    }

    private AdminUserProxyService service(StubWebClient stub) {
        return new AdminUserProxyService(stub.client(), tokens, overlays, audit, StubWebClient.callers(), ZoneId.of("UTC"));
    }

    private static AdminUserUpsertRequest request() {
        AdminUserUpsertRequest r = new AdminUserUpsertRequest();
        r.setFullName("Asha Rao");
        r.setEmail("asha.rao@example.com");
        r.setRole("ADMIN");
        r.setPhone("+919876543210");
        r.setHashedPassword("pw");
        r.setPermissions(List.of("view_customers"));
        return r;
    }

    @Test
    void listMergesOverlaysAndPaginates() {
        String page = "{\"success\":true,\"responseObject\":{\"content\":[" + userJson("u-1") + "," + userJson("u-2")
                + "],\"totalElements\":42,\"number\":1,\"size\":2}}";
        StubWebClient stub = StubWebClient.always(Reply.ok(page));
        AdminUserOverlay overlay = new AdminUserOverlay();
        overlay.setPermissions(List.of("p1"));
        overlay.setTotpEnabled(true);
        when(overlays.findByIds(List.of("u-1", "u-2"))).thenReturn(Map.of("u-1", overlay));

        PageResponse<AdminUserRecord> result = service(stub).list(1, 2);

        assertThat(result.getTotalElements()).isEqualTo(42);
        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getContent().get(0).getPermissions()).containsExactly("p1");
        assertThat(result.getContent().get(0).isTotpEnabled()).isTrue();
        assertThat(result.getContent().get(1).getPermissions()).isEmpty();
        assertThat(stub.last()).startsWith("GET /users?page=1&size=2");
        assertThat(stub.seen().get(0).headers().getFirst("Authorization")).isEqualTo("Bearer tok");
    }

    private static String userJson(String id) {
        return "{\"id\":\"" + id + "\",\"roles\":[\"ADMIN\"],\"fullName\":null,\"active\":false}";
    }

    @Test
    void getBuildsTheRecordFromUamAndOverlay() {
        AdminUserRecord r = service(StubWebClient.always(Reply.ok(USER))).get("u-1");

        assertThat(r.getFullName()).isEqualTo("Asha Rao");
        assertThat(r.getRole()).isEqualTo("ADMIN");
        assertThat(r.isActive()).isTrue();
        assertThat(r.getCreatedAt()).isNotNull();
        assertThat(r.getPermissions()).isEmpty();
    }

    @Test
    void uamBusinessFailureBecomesABadGateway() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"success\":false,\"message\":\"nope\"}"));
        assertThatThrownBy(() -> service(stub).get("u-1")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void createSendsNormalisedPhoneDerivedUsernameAndStoresOverlay() {
        StubWebClient stub = StubWebClient.always(Reply.ok(USER));

        AdminUserRecord r = service(stub).create(request(), ADMIN);

        assertThat(r.getId()).isEqualTo("u-1");
        assertThat(stub.last()).isEqualTo("POST /users");
        ArgumentCaptor<AdminUserOverlay> overlay = ArgumentCaptor.forClass(AdminUserOverlay.class);
        verify(overlays).save(overlay.capture());
        assertThat(overlay.getValue().getPermissions()).containsExactly("view_customers");
        assertThat(overlay.getValue().isForcePasswordChange()).isTrue();
        verify(audit).log(eq("a-1"), eq("SUPER_ADMIN"), eq("adminuser.create"), eq("AdminUser"), eq("u-1"),
                isNull(), isNull(), eq(true), isNull(), isNull(), isNull());
    }

    @Test
    void createRejectsAnInvalidPhoneWithoutCallingUam() {
        StubWebClient stub = StubWebClient.always(Reply.ok(USER));
        AdminUserUpsertRequest bad = request();
        bad.setPhone("nope");

        assertThatThrownBy(() -> service(stub).create(bad, ADMIN)).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThat(stub.seen()).isEmpty();
        verify(overlays, never()).save(any());
    }

    @Test
    void createWithShortEmailAndNoPermissionsStillDerivesAUsername() {
        StubWebClient stub = StubWebClient.always(Reply.ok(USER));
        AdminUserUpsertRequest r = request();
        r.setEmail("ab@x.com");
        r.setPermissions(null);

        service(stub).create(r, ADMIN);

        ArgumentCaptor<AdminUserOverlay> overlay = ArgumentCaptor.forClass(AdminUserOverlay.class);
        verify(overlays).save(overlay.capture());
        assertThat(overlay.getValue().getPermissions()).isEmpty();
    }

    @Test
    void updateKeepsExistingPermissionsWhenNoneSent() {
        AdminUserOverlay existing = new AdminUserOverlay();
        existing.setPermissions(List.of("keep"));
        when(overlays.findByIdOrDefault("u-1")).thenReturn(existing);
        StubWebClient stub = StubWebClient.always(Reply.ok(USER));
        AdminUserUpsertRequest r = request();
        r.setPermissions(null);

        service(stub).update("u-1", r, ADMIN);

        assertThat(stub.seen()).hasSize(2);
        assertThat(stub.last()).isEqualTo("PUT /users/u-1");
        assertThat(existing.getPermissions()).containsExactly("keep");
        verify(overlays).save(existing);
        verify(audit).log(eq("a-1"), any(), eq("adminuser.update"), any(), eq("u-1"), any(), any(), eq(true), any(), any(), any());
    }

    @Test
    void updateReplacesPermissionsWhenSent() {
        AdminUserOverlay existing = new AdminUserOverlay();
        when(overlays.findByIdOrDefault("u-1")).thenReturn(existing);

        service(StubWebClient.always(Reply.ok(USER))).update("u-1", request(), ADMIN);

        assertThat(existing.getPermissions()).containsExactly("view_customers");
    }

    @Test
    void toggleStatusDeactivatesAnActiveUserAndReactivatesAnInactiveOne() {
        StubWebClient active = StubWebClient.always(Reply.ok(USER));
        service(active).toggleStatus("u-1", ADMIN);
        assertThat(active.last()).isEqualTo("PATCH /users/u-1/status?status=INACTIVE");

        String inactive = USER.replace("\"active\":true", "\"active\":false");
        StubWebClient off = StubWebClient.always(Reply.ok(inactive));
        service(off).toggleStatus("u-1", ADMIN);
        assertThat(off.last()).isEqualTo("PATCH /users/u-1/status?status=ACTIVE");
        verify(audit, org.mockito.Mockito.times(2)).log(any(), any(), eq("adminuser.toggle-status"), any(), any(), any(), any(),
                eq(true), any(), any(), any());
    }

    @Test
    void deleteRemovesTheOverlayOnlyAfterUamAccepted() {
        StubWebClient ok = StubWebClient.always(Reply.ok("{}"));
        service(ok).delete("u-1", ADMIN);
        assertThat(ok.last()).isEqualTo("DELETE /users/u-1");
        verify(overlays).deleteById("u-1");

        StubWebClient fail = StubWebClient.always(Reply.status(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> service(fail).delete("u-2", ADMIN)).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(overlays, never()).deleteById("u-2");
    }

    @Test
    void existingPhoneRebuildsInternationalNumbersAndFallsBackToTheBareNumber() throws Exception {
        ObjectMapper m = new ObjectMapper();
        assertThat(AdminUserProxyService.existingPhone(m.readTree(
                "{\"phoneNumber\":{\"countryCode\":\"+91\",\"number\":\"98765 43210\"}}"))).isEqualTo("+919876543210");
        assertThat(AdminUserProxyService.existingPhone(m.readTree("{\"phoneNumber\":{\"number\":\"x1\"}}"))).isEqualTo("x1");
        assertThat(AdminUserProxyService.existingPhone(m.readTree("{}"))).isNull();
        assertThat(AdminUserProxyService.existingPhone(m.readTree("{\"phoneNumber\":{\"number\":\" \"}}"))).isEqualTo(" ");
    }
}
