package com.railcab.franchise.adapter.out.uam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.ResilienceProperties;
import com.railcab.franchise.config.UamProperties;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.UamAccess.ApplicationInfo;
import com.railcab.franchise.domain.UamAccess.UamUser;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilientCaller;

import reactor.core.publisher.Mono;

/** The UAM client against a stubbed server: the paths, the service token, the bodies and how each kind of answer is turned into a result or an error. */
class UamAccessClientTest {

    private final List<ClientRequest> requests = new ArrayList<>();
    private final List<String> bodies = new ArrayList<>();
    private Function<ClientRequest, ClientResponse> server = r -> json(HttpStatus.OK, "{\"success\":true,\"responseObject\":{}}");

    private static ClientResponse json(HttpStatus status, String body) {
        return ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build();
    }

    private UamAccessClient client() {
        ExchangeFunction exchange = request -> {
            requests.add(request);
            // The body is written by the real writer into a mock output message, so it can be read back.
            var out = new org.springframework.mock.http.client.reactive.MockClientHttpRequest(request.method(), request.url());
            request.writeTo(out, org.springframework.web.reactive.function.client.ExchangeStrategies.withDefaults()).block();
            bodies.add(out.getBodyAsString().block());
            return Mono.just(server.apply(request));
        };
        ResilienceProperties resilience = new ResilienceProperties(2000, 1, 5, 20, 10, 50f, 1000);
        return new UamAccessClient(WebClient.builder().exchangeFunction(exchange), new UamProperties("http://uam", resilience),
                new ResilientCaller("test-uam", resilience.toProfile()), new ObjectMapper(), "svc-token");
    }

    private void answer(String responseObject) {
        server = r -> json(HttpStatus.OK, "{\"success\":true,\"responseObject\":" + responseObject + "}");
    }

    @Test
    void everyCallCarriesTheServiceTokenAndGoesToTheFranchiseAccessApi() {
        answer("{\"exists\":true}");

        assertThat(client().applicationExists("MATRIMONY")).isTrue();

        ClientRequest request = requests.get(0);
        assertThat(request.url().toString()).isEqualTo("http://uam/api/v1/uam/internal/franchise-access/applications/MATRIMONY/exists");
        assertThat(request.headers().getFirst("X-Rider-Service-Token")).isEqualTo("svc-token");
        assertThat(request.method().name()).isEqualTo("GET");
    }

    @Test
    void theSubscribedApplicationsAndTheOperatingModelAreReadOnlyGets() {
        answer("{\"codes\":[\"ride\",\" MATRI_APP \",\"RIDE\",\"\"]}");
        assertThat(client().subscribedApplications("org-1")).containsExactly("MATRI_APP", "RIDE");
        assertThat(requests.get(0).url().toString()).isEqualTo("http://uam/api/v1/uam/internal/franchise-access/tenants/org-1/subscriptions");

        answer("{\"organizationId\":\"org-1\",\"date\":\"2026-11-08\",\"model\":\"HYBRID\"}");
        assertThat(client().operatingModel("org-1")).isEqualTo("HYBRID");
        assertThat(requests.get(1).url().toString()).isEqualTo("http://uam/api/v1/uam/internal/organizations/org-1/operating-model");
        assertThat(requests).extracting(r -> r.method().name()).containsOnly("GET");
        assertThat(requests.get(1).headers().getFirst("X-Rider-Service-Token")).isEqualTo("svc-token");
    }

    @Test
    void theOrganizationsTimeZoneComesFromTheOperatingModelAnswer() {
        answer("{\"organizationId\":\"org-1\",\"model\":\"FRANCHISE\",\"timeZone\":\"Asia/Dubai\"}");
        assertThat(client().organizationTimeZone("org-1")).contains("Asia/Dubai");

        answer("{\"organizationId\":\"org-1\",\"model\":\"FRANCHISE\"}");
        assertThat(client().organizationTimeZone("org-1")).isEmpty();
        assertThat(requests.get(0).url().toString()).isEqualTo("http://uam/api/v1/uam/internal/organizations/org-1/operating-model");
    }

    @Test
    void anApplicationIsDescribedOrEmptyWhenUamDoesNotKnowIt() {
        answer("{\"found\":true,\"code\":\"RIDE\",\"name\":\"Ride\",\"landingPage\":\"https://r.example\",\"baseUrl\":null}");
        Optional<ApplicationInfo> found = client().application("RIDE");
        assertThat(found).contains(new ApplicationInfo("RIDE", "Ride", "https://r.example", null));

        answer("{\"found\":false}");
        assertThat(client().application("X")).isEmpty();
        server = r -> json(HttpStatus.NOT_FOUND, "{\"message\":\"no\"}");
        assertThat(client().application("X")).isEmpty();
        server = r -> json(HttpStatus.OK, "");
        assertThat(client().application("X")).isEmpty();
    }

    @Test
    void usersAreFoundByEmailOrIdAndTheEmailIsEncodedSoAPlusStaysAPlus() {
        answer("{\"found\":true,\"userId\":\"u1\",\"displayName\":\"Asha\",\"email\":\"a+b@x.co\",\"roles\":[\"FRANCHISE_AGENT\",\"X\"]}");

        Optional<UamUser> user = client().userByEmail("org-a", "a+b@x.co");

        assertThat(user).contains(new UamUser("u1", "Asha", "a+b@x.co", List.of("FRANCHISE_AGENT", "X")));
        assertThat(requests.get(0).url().getRawQuery()).isEqualTo("email=a%2Bb%40x.co&tenantId=org-a");
        assertThat(client().user("org-a", "u1")).isPresent();
        assertThat(requests.get(1).url().getPath()).endsWith("/users/u1");
        answer("{\"found\":false}");
        assertThat(client().userByEmail("org-a", "n@x.co")).isEmpty();
        assertThat(client().user("org-a", "nobody")).isEmpty();
    }

    @Test
    void membershipSupportEmailRoleCodesAndEmailInUseAreRead() {
        UamAccessClient client = client();
        answer("{\"active\":true}");
        assertThat(client.isActiveMember("org-a", "u1")).isTrue();
        assertThat(requests.get(0).url().getPath()).endsWith("/tenants/org-a/members/u1");
        answer("{\"email\":\"help@x.co\"}");
        assertThat(client.supportEmail("org-a")).contains("help@x.co");
        answer("{\"email\":null}");
        assertThat(client.supportEmail("org-a")).isEmpty();
        answer("{\"codes\":[\"sales\",\"Admin\"]}");
        assertThat(client.roleCodes("org-a")).containsExactlyInAnyOrder("SALES", "ADMIN");
        answer("{\"inUse\":true}");
        assertThat(client.emailInUse("org-a", "a@x.co")).isTrue();
        answer("{}");
        assertThat(client.emailInUse("org-a", "a@x.co")).isFalse();
    }

    @Test
    void subscriptionAndPrivilegeAreReadOnlyCallsThatNeverWrite() {
        UamAccessClient client = client();
        answer("{\"subscribed\":true,\"organizationName\":\"Acme\",\"applicationName\":\"Matrimony\"}");
        assertThat(client.subscription("org-a", "MATRIMONY")).isEqualTo(new com.railcab.franchise.domain.UamAccess.SubscriptionStatus(true, "Acme", "Matrimony"));
        assertThat(client.isSubscribed("org-a", "MATRIMONY")).isTrue();
        answer("{\"subscribed\":false}");
        assertThat(client.isSubscribed("org-a", "RIDE")).isFalse();
        answer("{\"granted\":true}");
        assertThat(client.holdsPrivilege("org-a", "u1", "COMMISSION_PLAN_CREATE")).isTrue();
        answer("{}");
        assertThat(client.holdsPrivilege("org-a", "u1", "COMMISSION_PLAN_CREATE")).isFalse();

        assertThat(requests).extracting(r -> r.method().name() + " " + r.url().getPath().replace("/api/v1/uam/internal/franchise-access", "")).containsExactly(
                "GET /tenants/org-a/subscriptions/MATRIMONY", "GET /tenants/org-a/subscriptions/MATRIMONY", "GET /tenants/org-a/subscriptions/RIDE",
                "GET /tenants/org-a/users/u1/privileges/COMMISSION_PLAN_CREATE", "GET /tenants/org-a/users/u1/privileges/COMMISSION_PLAN_CREATE");
    }

    @Test
    void theWritesSendTheContractBodies() {
        UamAccessClient client = client();

        client.addMember("org-a", "u1", "admin");
        client.ensureRole("FRANCHISE_OWNER", "Franchise owner", "Runs a franchise", Set.of("B", "A"));
        client.addRoles("org-a", "u1", Set.of("Y", "X"));

        assertThat(requests).extracting(r -> r.method().name() + " " + r.url().getPath().replace("/api/v1/uam/internal/franchise-access", "")).containsExactly(
                "POST /tenants/org-a/members", "POST /roles/ensure", "POST /users/u1/roles");
        assertThat(bodies.get(0)).isEqualTo("{\"userId\":\"u1\",\"actor\":\"admin\"}");
        assertThat(bodies.get(1)).isEqualTo("{\"roleCode\":\"FRANCHISE_OWNER\",\"name\":\"Franchise owner\",\"description\":\"Runs a franchise\",\"privileges\":[\"A\",\"B\"]}");
        assertThat(bodies.get(2)).isEqualTo("{\"roleCodes\":[\"X\",\"Y\"]}");
        assertThat(requests.get(1).headers().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
    }

    @Test
    void aLoginIsCreatedAndItsIdReturned() {
        answer("{\"userId\":\"new-1\"}");

        String id = client().createLogin("org-a", "a@x.co", "Asha", null, List.of("FRANCHISE_AGENT"));

        assertThat(id).isEqualTo("new-1");
        assertThat(bodies.get(0)).isEqualTo("{\"email\":\"a@x.co\",\"name\":\"Asha\",\"phone\":null,\"roleCodes\":[\"FRANCHISE_AGENT\"]}");
        answer("{}");
        assertThatThrownBy(() -> client().createLogin("org-a", "a@x.co", "Asha", null, List.of())).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("did not return its id");
    }

    @Test
    void aCreateLoginThatFailsIsNeverRetriedButAReadIs() {
        int[] calls = {0};
        server = r -> {
            calls[0]++;
            return json(HttpStatus.SERVICE_UNAVAILABLE, "{}");
        };
        ResilienceProperties twice = new ResilienceProperties(2000, 2, 5, 20, 10, 100f, 1000);
        ExchangeFunction exchange = r -> Mono.just(server.apply(r));
        UamAccessClient retrying = new UamAccessClient(WebClient.builder().exchangeFunction(exchange), new UamProperties("http://uam", twice),
                new ResilientCaller("retry-uam", twice.toProfile()), new ObjectMapper(), "t");

        assertThatThrownBy(() -> retrying.createLogin("org-a", "a@x.co", "A", null, List.of())).isInstanceOf(DownstreamUnavailableException.class);
        assertThat(calls[0]).isEqualTo(1);
        assertThatThrownBy(() -> retrying.applicationExists("X")).isInstanceOf(DownstreamUnavailableException.class);
        assertThat(calls[0]).isEqualTo(3);
    }

    @Test
    void uamsRefusalsKeepTheirMeaning() {
        server = r -> json(HttpStatus.CONFLICT, "{\"success\":false,\"message\":\"Role already exists\"}");
        assertThatThrownBy(() -> client().ensureRole("R", "n", "d", Set.of())).isInstanceOf(FranchiseException.class)
                .hasMessage("Role already exists").extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT);

        server = r -> json(HttpStatus.BAD_REQUEST, "{\"message\":\"bad\"}");
        assertThatThrownBy(() -> client().addRoles("org-a", "u", Set.of("R"))).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.INVALID);

        server = r -> json(HttpStatus.NOT_FOUND, "{\"message\":\"no such user\"}");
        assertThatThrownBy(() -> client().addRoles("org-a", "u", Set.of("R"))).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);

        server = r -> json(HttpStatus.FORBIDDEN, "not json at all");
        assertThatThrownBy(() -> client().addRoles("org-a", "u", Set.of("R"))).isInstanceOf(IllegalStateException.class).hasMessageContaining("403");
    }

    @Test
    void everyAccountLookupAndRoleGrantNamesTheOrganization() {
        UamAccessClient client = client();
        answer("{\"found\":true,\"userId\":\"u1\",\"roles\":[]}");

        client.user("org-a", "u1");
        client.emailInUse("org-a", "a@x.co");
        client.addRoles("org-a", "u1", Set.of("R"));

        assertThat(requests).extracting(r -> r.url().getRawQuery()).containsExactly("tenantId=org-a", "email=a%40x.co&tenantId=org-a", "tenantId=org-a");
    }

    @Test
    void aLoginIsDeletedByIdAndAnAlreadyGoneLoginIsNotAnError() {
        UamAccessClient client = client();

        client.deleteLogin("org-a", "new-1");
        server = r -> json(HttpStatus.NOT_FOUND, "{\"message\":\"no such user\"}");
        client.deleteLogin("org-a", "new-1");
        server = r -> json(HttpStatus.CONFLICT, "{\"message\":\"in use\"}");

        assertThat(requests.get(0).method().name()).isEqualTo("DELETE");
        assertThat(requests.get(0).url().getPath()).endsWith("/tenants/org-a/logins/new-1");
        assertThatThrownBy(() -> client.deleteLogin("org-a", "new-1")).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
    }

    @Test
    void uamsRefusalOfARoleIsAClearConflictOrInvalidError() {
        server = r -> json(HttpStatus.CONFLICT, "{\"message\":\"That role belongs to another organization\"}");
        assertThatThrownBy(() -> client().addRoles("org-a", "u", Set.of("OTHER"))).isInstanceOf(FranchiseException.class)
                .hasMessage("That role belongs to another organization").extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
        server = r -> json(HttpStatus.UNPROCESSABLE_CONTENT, "{\"message\":\"Privilege not allowed\"}");
        assertThatThrownBy(() -> client().ensureRole("R", "n", "d", Set.of("ANY"))).isInstanceOf(FranchiseException.class)
                .hasMessage("Privilege not allowed").extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.INVALID);
    }

    @Test
    void anAnswerThatIsNotJsonIsAnError() {
        server = r -> json(HttpStatus.OK, "<html>");

        assertThatThrownBy(() -> client().applicationExists("X")).isInstanceOf(IllegalStateException.class).hasMessageContaining("not JSON");
    }
}
