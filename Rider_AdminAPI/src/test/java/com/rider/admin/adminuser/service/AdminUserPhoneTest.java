package com.rider.admin.adminuser.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class AdminUserPhoneTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private String phoneOf(String json) throws Exception {
        return AdminUserProxyService.existingPhone(mapper.readTree(json));
    }

    @Test
    void keepsTheUsersOwnCountryCode() throws Exception {
        assertEquals("+12025550123", phoneOf("{\"phoneNumber\":{\"countryCode\":\"+1\",\"number\":\"2025550123\"}}"));
        assertEquals("+971501234567", phoneOf("{\"phoneNumber\":{\"countryCode\":\"971\",\"number\":\"501234567\"}}"));
        assertEquals("+919876543210", phoneOf("{\"phoneNumber\":{\"countryCode\":\"+91\",\"number\":\"9876543210\"}}"));
    }

    @Test
    void bareLegacyNumberIsReadAsDefaultRegion() throws Exception {
        assertEquals("+919876543210", phoneOf("{\"phoneNumber\":{\"number\":\"9876543210\"}}"));
    }

    @Test
    void missingNumberStaysNull() throws Exception {
        assertNull(phoneOf("{}"));
    }
}
