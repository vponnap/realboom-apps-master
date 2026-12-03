package com.railcab.reports.setup.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.reactive.function.client.WebClient;

import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.merchant.repository.MerchantDirectoryRepository;
import com.railcab.reports.setup.merchant.repository.MerchantDirectorySearchFilter;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.sun.net.httpserver.HttpServer;

class MerchantServiceImplTest {

    private HttpServer server;
    private final AtomicReference<String> responseBody = new AtomicReference<>("[]");
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private MerchantDirectoryRepository directory;
    private SystemConfigurationRepository systemConfigs;
    private MerchantServiceImpl service;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/merchants", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = responseBody.get().getBytes();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/fail", exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
        directory = mock(MerchantDirectoryRepository.class);
        systemConfigs = mock(SystemConfigurationRepository.class);
        service = new MerchantServiceImpl(WebClient.create(), directory, systemConfigs);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private String url(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    private Map<String, Object> payload(Map<String, Object> requestObject) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("requestObject", requestObject);
        return payload;
    }

    private Map<String, Object> request(String token, String productName) {
        Map<String, Object> req = new HashMap<>();
        req.put("merchantConfigEndpoint", url("/merchants"));
        if (token != null) {
            req.put("authToken", token);
        }
        if (productName != null) {
            req.put("productName", productName);
        }
        return req;
    }

    @Test
    void idListsComeFromTheDirectory() {
        when(directory.findAllMids()).thenReturn(List.of("m1"));
        when(directory.findAllMidsByProductName("RIDES")).thenReturn(List.of("m2"));

        assertThat(service.getAllMerchantIds()).containsExactly("m1");
        assertThat(service.getAllMerchantIds("RIDES")).containsExactly("m2");
    }

    @Test
    void lookupRequiresAnIdentityAndUsesTheRequestProduct() {
        MerchantDirectoryEntry found = new MerchantDirectoryEntry();
        when(directory.findByIdentity("m1", "RIDES")).thenReturn(Optional.of(found));
        when(directory.findByIdentity("m2", null)).thenReturn(Optional.empty());

        assertThat(service.getMerchantDirectoryEntry(null)).isNull();
        assertThat(service.getMerchantDirectoryEntry(new CommonRequestObject())).isNull();
        assertThat(service.getMerchantDirectoryEntry(CommonRequestObject.buildRequest(true, null, 5))).isNull();
        assertThat(service.getMerchantDirectoryEntry(CommonRequestObject.buildRequest(true, null, Map.of("x", "y"))))
                .isNull();
        assertThat(service.getMerchantDirectoryEntry(CommonRequestObject.buildRequest(true, null, " "))).isNull();
        assertThat(service.getMerchantDirectoryEntry(
                CommonRequestObject.buildRequest(true, null, Map.of("mid", "m1", "productName", "RIDES"))))
                .isSameAs(found);
        assertThat(service.getMerchantDirectoryEntry(CommonRequestObject.buildRequest(true, null, "m2"))).isNull();
    }

    @Test
    void directorySearchBuildsAFilterAndClampsPaging() {
        Map<String, Object> filters = new HashMap<>();
        filters.put("productName", "FROM_MAP");
        filters.put("merchantId", "id");
        filters.put("mid", "mid");
        filters.put("merchantName", "name");
        filters.put("merchantStatus", "ACTIVE");
        filters.put("status", " ");
        filters.put("tenantId", "t");
        filters.put("organizationId", "o");
        CommonRequestObject req = CommonRequestObject.buildRequest(true, null, filters);
        req.setPage(2);
        req.setSize(5000);

        service.getMerchantDirectory(req);

        ArgumentCaptor<MerchantDirectorySearchFilter> filter = ArgumentCaptor.forClass(MerchantDirectorySearchFilter.class);
        verify(directory).search(filter.capture(), eq(2), eq(1000));
        assertThat(filter.getValue().productName()).isEqualTo("FROM_MAP");
        assertThat(filter.getValue().status()).isNull();
        assertThat(filter.getValue().tenantId()).isEqualTo("t");

        service.getMerchantDirectory(null);
        verify(directory).search(any(), eq(0), eq(1000));
    }

    @Test
    void directorySearchPrefersTheRequestProductAndDefaultsBadPaging() {
        CommonRequestObject req = CommonRequestObject.buildRequest(true, null, Map.of("productName", "MAP"));
        req.setProductName("REQ");
        req.setPage(-3);
        req.setSize(0);

        service.getMerchantDirectory(req);

        ArgumentCaptor<MerchantDirectorySearchFilter> filter = ArgumentCaptor.forClass(MerchantDirectorySearchFilter.class);
        verify(directory).search(filter.capture(), eq(0), eq(1000));
        assertThat(filter.getValue().productName()).isEqualTo("REQ");
    }

    @Test
    void remoteMerchantsAreInsertedOrUpdatedPerProduct() {
        responseBody.set("{\"responseObject\":{\"records\":[" + "{\"id\":\"1\",\"merchantNumber\":\"M1\",\"merchantName\":\"A\","
                + "\"merchantStatus\":\"ACTIVE\",\"orchestrationEnabled\":true,\"status\":\"X\"},"
                + "{\"merchantId\":\"2\",\"mid\":\"M2\",\"orchestrationEnabled\":\"false\",\"status\":\"INACTIVE\"},"
                + "{\"merchantName\":\"no identity\"}]}}");
        MerchantDirectoryEntry existing = new MerchantDirectoryEntry();
        when(directory.findByProductNameAndMid("RIDES", "M1")).thenReturn(Optional.of(existing));
        when(directory.findByProductNameAndMid("RIDES", "M2")).thenReturn(Optional.empty());

        Object response = service.getMerchantDetails(payload(request("token-1", "RIDES")));

        assertThat(response).isInstanceOf(Map.class);
        assertThat(authorization.get()).isEqualTo("Bearer token-1");
        verify(directory).update(existing);
        assertThat(existing.getStatus()).isEqualTo("ACTIVE");
        assertThat(existing.getProductName()).isEqualTo("RIDES");
        ArgumentCaptor<MerchantDirectoryEntry> saved = ArgumentCaptor.forClass(MerchantDirectoryEntry.class);
        verify(directory).save(saved.capture());
        assertThat(saved.getValue().getMid()).isEqualTo("M2");
        assertThat(saved.getValue().getStatus()).isEqualTo("INACTIVE");
        assertThat(saved.getValue().getOrchestrationEnabled()).isFalse();
    }

    @Test
    void bearerPrefixedTokensAreForwardedUnchanged() {
        responseBody.set("[]");

        service.getMerchantDetails(payload(request("  Bearer abc ", "RIDES")));

        assertThat(authorization.get()).isEqualTo("Bearer abc");
        verify(directory, never()).save(any());
    }

    @Test
    void missingProductNameIsResolvedFromSystemConfigurationOrDefaulted() {
        responseBody.set("[{\"mid\":\"M1\"}]");
        SystemConfiguration config = new SystemConfiguration();
        config.setProductName("FROM_CONFIG");
        when(systemConfigs.findByMerchantConfigEndpointActiveNotDeleted(anyString())).thenReturn(Optional.of(config));

        service.getMerchantDetails(payload(request(null, null)));
        verify(directory).save(any());
        verify(directory).findByProductNameAndMid("FROM_CONFIG", "M1");

        when(systemConfigs.findByMerchantConfigEndpointActiveNotDeleted(anyString()))
                .thenThrow(new IllegalStateException("db"));
        service.getMerchantDetails(payload(request(null, " ")));
        verify(directory).findByProductNameAndMid("DEFAULT_PRODUCT", "M1");
    }

    @Test
    void alternativeResponseEnvelopesAreUnwrapped() {
        for (String body : List.of("{\"data\":[{\"mid\":\"A\"}]}", "{\"result\":{\"merchants\":[{\"mid\":\"A\"}]}}",
                "{\"records\":[{\"mid\":\"A\"}]}", "{\"content\":[{\"mid\":\"A\"}]}")) {
            responseBody.set(body);
            service.getMerchantDetails(payload(request(null, "P")));
        }
        verify(directory, org.mockito.Mockito.times(4)).findByProductNameAndMid("P", "A");

        responseBody.set("{\"unknown\":1}");
        service.getMerchantDetails(payload(request(null, "P")));
        responseBody.set("{\"responseObject\":\"text\"}");
        service.getMerchantDetails(payload(request(null, "P")));
        verify(directory, org.mockito.Mockito.times(4)).findByProductNameAndMid(anyString(), anyString());
    }

    @Test
    void invalidRequestsAndRemoteFailuresAreWrapped() {
        assertThatThrownBy(() -> service.getMerchantDetails(new HashMap<>()))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("requestObject is missing");
        assertThatThrownBy(() -> service.getMerchantDetails(payload(new HashMap<>())))
                .hasMessageContaining("merchantConfigEndpoint is missing");

        Map<String, Object> failing = request(null, "P");
        failing.put("merchantConfigEndpoint", url("/fail"));
        assertThatThrownBy(() -> service.getMerchantDetails(payload(failing)))
                .hasMessageContaining("Failed to fetch merchant details");
    }

    @Test
    void entriesWithoutAProductAreCountedAsSkippedNotSaved() {
        responseBody.set("[{\"mid\":\"M1\"}]");
        Map<String, Object> req = request(null, null);
        when(systemConfigs.findByMerchantConfigEndpointActiveNotDeleted(anyString())).thenReturn(Optional.empty());

        service.getMerchantDetails(payload(req));

        verify(directory).findByProductNameAndMid(eq("DEFAULT_PRODUCT"), anyString());
        verify(directory, never()).search(any(), anyInt(), anyInt());
    }
}
