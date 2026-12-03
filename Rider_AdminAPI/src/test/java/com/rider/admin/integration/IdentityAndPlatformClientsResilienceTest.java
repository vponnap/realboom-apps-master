package com.rider.admin.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.adminuser.dto.AdminUserRecord;
import com.rider.admin.adminuser.model.AdminUserOverlay;
import com.rider.admin.adminuser.repository.AdminUserOverlayRepository;
import com.rider.admin.adminuser.service.AdminUserProxyService;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.integration.dms.DmsClient;
import com.rider.admin.integration.registry.EurekaRegistryClient;
import com.rider.admin.integration.resilience.AdminResilienceProperties;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.integration.uam.UamClient;
import com.rider.admin.integration.uam.UamServiceTokenProvider;
import com.rider.admin.integration.uam.UamUserSummary;
import com.rider.admin.integration.workflow.WorkflowIntegrationException;
import com.rider.admin.integration.workflow.WorkflowServiceClient;
import com.rider.admin.shared.exception.riderException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The UAM, DMS, Workflow and registry clients: GETs retry, writes never do, an outage is a 503 and never "empty". */
class IdentityAndPlatformClientsResilienceTest {

    private static final int LIGHT_ATTEMPTS = DownstreamDefaults.forDownstream(DownstreamDefaults.UAM).maxAttempts();
    private static final String UAM_USER = "{\"success\":true,\"responseObject\":{\"id\":\"u-1\",\"roles\":[\"DRIVER\"]}}";
    private static final String DMS_LIST = "{\"success\":true,\"responseObject\":[]}";
    private static final String UAM_ADMIN_USER = "{\"success\":true,\"responseObject\":{\"id\":\"u-1\",\"fullName\":null,"
            + "\"email\":\"a@b.c\",\"roles\":[\"ADMIN\"],\"active\":true}}";

    /** Answers from {@code statuses} in order (the last repeats) with {@code okBody} on 2xx, recording every request. */
    private static WebClient stub(List<ClientRequest> seen, String okBody, HttpStatus... statuses) {
        return WebClient.builder().exchangeFunction(request -> {
            int n = seen.size();
            seen.add(request);
            HttpStatus s = statuses[Math.min(n, statuses.length - 1)];
            ClientResponse.Builder b = ClientResponse.create(s).header("Content-Type", "application/json");
            return Mono.just(b.body(s.is2xxSuccessful() ? okBody : "{\"message\":\"boom\"}").build());
        }).build();
    }

    private static ResilientCallers callers() {
        return new ResilientCallers(new AdminResilienceProperties());
    }

    private static UamServiceTokenProvider tokens() {
        UamServiceTokenProvider tokens = mock(UamServiceTokenProvider.class);
        when(tokens.mintServiceToken()).thenReturn("t");
        return tokens;
    }

    // ── UAM lookups ─────────────────────────────────────────────────────────

    @Test
    void uamLookup_retriesATransientFailure() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        UamClient client = new UamClient(stub(seen, UAM_USER, HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.OK), tokens(), callers());

        Optional<UamUserSummary> user = client.findByPhone("9876543210");

        assertThat(user).hasValueSatisfying(u -> assertThat(u.id()).isEqualTo("u-1"));
        assertThat(seen).hasSize(2);
        assertThat(seen).allSatisfy(r -> assertThat(r.headers().getFirst("Authorization")).isEqualTo("Bearer t"));
    }

    @Test
    void uamOutage_isA503NotAnEmptyResult() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        UamClient client = new UamClient(stub(seen, UAM_USER, HttpStatus.BAD_GATEWAY), tokens(), callers());

        assertThatThrownBy(() -> client.findById("u-1")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(seen).hasSize(LIGHT_ATTEMPTS);
    }

    @Test
    void uamNotFound_isEmptyAndNotRetried() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        UamClient client = new UamClient(stub(seen, UAM_USER, HttpStatus.NOT_FOUND), tokens(), callers());

        assertThat(client.findById("missing")).isEmpty();
        assertThat(seen).hasSize(1);
        assertThat(client.findByPhone(" ")).isEmpty();
        assertThat(seen).hasSize(1);
    }

    // ── DMS ─────────────────────────────────────────────────────────────────

    @Test
    void dmsListing_retriesATransientFailure() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        DmsClient client = new DmsClient(stub(seen, DMS_LIST, HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.OK), callers());

        assertThat(client.listForDriver("d-1", "admin-1")).isEmpty();
        assertThat(seen.get(0).headers().getFirst("X-User-Id")).isEqualTo("admin-1");
        assertThat(seen.size()).isGreaterThan(2);
    }

    @Test
    void dmsOutage_isA503NotAnEmptyList() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        DmsClient client = new DmsClient(stub(seen, DMS_LIST, HttpStatus.SERVICE_UNAVAILABLE), callers());

        assertThatThrownBy(() -> client.listForDriver("d-1", "admin-1")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(seen).hasSize(LIGHT_ATTEMPTS);
    }

    // ── Workflow ────────────────────────────────────────────────────────────

    private static WorkflowServiceClient workflow(List<ClientRequest> seen, String body, HttpStatus... statuses) {
        return new WorkflowServiceClient(stub(seen, body, statuses), new ObjectMapper(), callers());
    }

    @Test
    void workflowRead_retriesATransientFailure() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        WorkflowServiceClient client = workflow(seen, "[]", HttpStatus.BAD_GATEWAY, HttpStatus.OK);

        assertThat(client.listTasks("generic-review", "SUPPORT_TICKET")).isEmpty();
        assertThat(seen).hasSize(2);
    }

    @Test
    void workflowStartReview_isNeverRetried_andAnOutageIsA503() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        WorkflowServiceClient client = workflow(seen, "{}", HttpStatus.SERVICE_UNAVAILABLE);

        assertThatThrownBy(() -> client.startReview("SUPPORT_TICKET", "t-1", "generic-review", "http://cb", Map.of()))
                .isInstanceOfSatisfying(riderException.class,
                        e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(seen).hasSize(1);
    }

    @Test
    void workflowCompleteTask_isNeverRetried() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        WorkflowServiceClient client = workflow(seen, "{}", HttpStatus.SERVICE_UNAVAILABLE);

        assertThatThrownBy(() -> client.completeTask("task-1", "APPROVED", null)).isInstanceOf(riderException.class);
        assertThat(seen).hasSize(1);
    }

    @Test
    void workflowRejection_keepsTheExistingIntegrationExceptionContract() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        WorkflowServiceClient client = workflow(seen, "{}", HttpStatus.BAD_REQUEST);

        assertThatThrownBy(() -> client.startReview("SUPPORT_TICKET", "t-1", "generic-review", "http://cb", Map.of()))
                .isInstanceOf(WorkflowIntegrationException.class);
        assertThat(seen).hasSize(1);
    }

    // ── Registry ────────────────────────────────────────────────────────────

    @Test
    void registryWithoutAnAddress_isA503() {
        EurekaRegistryClient client = new EurekaRegistryClient("", callers());

        assertThatThrownBy(client::applications).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    // ── UAM user CRUD proxy ─────────────────────────────────────────────────

    private static AdminUserProxyService proxy(List<ClientRequest> seen, HttpStatus... statuses) {
        AdminUserOverlayRepository overlays = mock(AdminUserOverlayRepository.class);
        when(overlays.findByIdOrDefault("u-1")).thenReturn(new AdminUserOverlay());
        return new AdminUserProxyService(stub(seen, UAM_ADMIN_USER, statuses), tokens(), overlays,
                mock(AuditService.class), callers(), java.time.ZoneId.of("UTC"));
    }

    @Test
    void adminUserRead_retriesATransientFailure() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        AdminUserRecord record = proxy(seen, HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.OK).get("u-1");

        assertThat(record.getId()).isEqualTo("u-1");
        assertThat(seen).hasSize(2);
    }

    @Test
    void adminUserDelete_isNeverRetried() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        AdminUserProxyService service = proxy(seen, HttpStatus.SERVICE_UNAVAILABLE);

        assertThatThrownBy(() -> service.delete("u-1", mock(com.rider.admin.shared.security.AuthContext.class)))
                .isInstanceOfSatisfying(riderException.class,
                        e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(seen).hasSize(1);
    }
}
