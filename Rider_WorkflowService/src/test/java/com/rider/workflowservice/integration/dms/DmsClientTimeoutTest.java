package com.rider.workflowservice.integration.dms;

import com.rider.workflowservice.config.OutboundHttp;
import com.rider.workflowservice.exception.BadGatewayException;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.net.ServerSocket;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A document store that accepts the connection but never answers must not hang the caller: it fails within the timeout. */
class DmsClientTimeoutTest {

    @Test
    void aSilentDocumentStoreIsAbandonedAtTheTimeoutAndSurfacesAsABadGateway() throws Exception {
        try (ServerSocket silent = new ServerSocket(0)) {
            WebClient web = WebClient.builder()
                    .clientConnector(OutboundHttp.connector(Duration.ofMillis(500), Duration.ofMillis(5_000)))
                    .baseUrl("http://127.0.0.1:" + silent.getLocalPort()).build();
            DmsClient dms = new DmsClient(web, 700, 700);

            long start = System.currentTimeMillis();
            assertThrows(BadGatewayException.class, () -> dms.upload("cat", "owner", new byte[]{1, 2, 3}, "a.pdf", "u1"));
            assertThrows(BadGatewayException.class, () -> dms.metadata("doc-1", "u1"));
            assertTrue(System.currentTimeMillis() - start < 8_000, "gave up at the configured timeouts instead of waiting");
        }
    }
}
