package com.rider.workflowservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UamUserDirectoryTest {

    private static final String DISCOVERY = "http://REALBOOM-UAM/api/v1/uam";

    @Test
    void withoutAnExplicitAddressUamIsFoundByItsEurekaName() {
        assertEquals(DISCOVERY, UamUserDirectory.baseUrl("", DISCOVERY));
        assertEquals(DISCOVERY, UamUserDirectory.baseUrl(null, DISCOVERY));
        assertEquals(DISCOVERY, UamUserDirectory.baseUrl("   ", DISCOVERY));
    }

    @Test
    void aBareHostGetsUamsApiPath() {
        assertEquals("http://rider-uam:9003/api/v1/uam", UamUserDirectory.baseUrl("http://rider-uam:9003", DISCOVERY));
        assertEquals("http://rider-uam:9003/api/v1/uam", UamUserDirectory.baseUrl("http://rider-uam:9003/", DISCOVERY));
    }

    @Test
    void anAddressThatAlreadyHasThePathIsKept() {
        assertEquals("http://rider-uam:9003/api/v1/uam", UamUserDirectory.baseUrl("http://rider-uam:9003/api/v1/uam/", DISCOVERY));
    }

    /** Nothing listens on port 1: UAM is "down". */
    private static UamUserDirectory unreachableUam() {
        return new UamUserDirectory("http://127.0.0.1:1", DISCOVERY, WebClient.builder(),
                "a-test-secret-of-at-least-32-characters-long", 500, 1000, 1000, "service-secret");
    }

    @Test
    void whenUamIsDownWhoIsAssignedIsAnErrorNotAnEmptyAnswer() {
        UamUserDirectory uam = unreachableUam();

        assertThrows(DownstreamUnavailableException.class, () -> uam.userIdsWithRole("ADMIN"));
    }

    @Test
    void whenUamIsDownExistenceChecksSayUnavailableAndContactsAreSimplyMissing() {
        UamUserDirectory uam = unreachableUam();

        assertEquals(UamUserDirectory.Lookup.UNAVAILABLE, uam.lookup("u1"));
        assertEquals(UamUserDirectory.Lookup.UNAVAILABLE, uam.lookupRole("ADMIN"));
        assertTrue(uam.contactOf("u1").isEmpty());
    }
}
