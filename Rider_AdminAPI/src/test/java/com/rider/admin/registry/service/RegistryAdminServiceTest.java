package com.rider.admin.registry.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.registry.dto.RegistryAppView;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistryAdminServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static List<RegistryAppView> map(String json) throws Exception {
        return RegistryAdminService.toApps(MAPPER.readTree(json));
    }

    @Test
    void mapsAppsAndInstances_sortedByName() throws Exception {
        List<RegistryAppView> apps = map("""
                {"applications":{"application":[
                  {"name":"REALBOOM-RIDESERVICE","instance":[
                    {"instanceId":"ride:2","hostName":"h2","ipAddr":"10.0.0.2","status":"DOWN","port":{"$":9013},
                     "leaseInfo":{"registrationTimestamp":1700000000000,"serviceUpTimestamp":0,"lastRenewalTimestamp":1700000060000},
                     "metadata":{"zone":"region1"}}]},
                  {"name":"REALBOOM-PAYMENTSERVICE","instance":[
                    {"instanceId":"pay:1","hostName":"h1","ipAddr":"10.0.0.1","status":"UP","port":{"$":9014}}]}
                ]}}""");

        assertEquals(2, apps.size());
        assertEquals("REALBOOM-PAYMENTSERVICE", apps.get(0).name());
        var ride = apps.get(1).instances().get(0);
        assertEquals("DOWN", ride.status());
        assertEquals(9013, ride.port());
        assertEquals("region1", ride.zone());
        assertEquals("2023-11-14T22:13:20Z", ride.registeredAt());
        assertNull(ride.upSince()); // 0 means "never"
        assertEquals("2023-11-14T22:14:20Z", ride.lastRenewedAt());
    }

    @Test
    void acceptsASingleApplicationAndInstanceWrittenAsObjects() throws Exception {
        List<RegistryAppView> apps = map("""
                {"applications":{"application":{"name":"UAM","instance":{"instanceId":"uam:1","status":"UP"}}}}""");

        assertEquals(1, apps.size());
        assertEquals("uam:1", apps.get(0).instances().get(0).instanceId());
    }

    @Test
    void noApplications_isAnEmptyList() throws Exception {
        assertTrue(map("{\"applications\":{}}").isEmpty());
        assertTrue(RegistryAdminService.toApps(null).isEmpty());
    }

    @Test
    void anInstanceWithoutAStatusIsUnknown() throws Exception {
        List<RegistryAppView> apps = map("{\"applications\":{\"application\":[{\"name\":\"X\",\"instance\":[{\"instanceId\":\"x:1\"}]}]}}");

        assertEquals("UNKNOWN", apps.get(0).instances().get(0).status());
    }
}
