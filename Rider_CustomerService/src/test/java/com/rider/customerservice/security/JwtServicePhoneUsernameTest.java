package com.rider.customerservice.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class JwtServicePhoneUsernameTest {

    @Test
    void phoneShapedUsernamesBecomeE164() {
        assertEquals("+919876543210", JwtService.phoneFromUsername("9876543210"));
        assertEquals("+919876543210", JwtService.phoneFromUsername("+919876543210"));
        assertEquals("+12025550123", JwtService.phoneFromUsername("+12025550123"));
        assertEquals("+971501234567", JwtService.phoneFromUsername("+971501234567"));
    }

    @Test
    void otherUsernamesAreNotPhones() {
        assertNull(JwtService.phoneFromUsername("asha@example.com"));
        assertNull(JwtService.phoneFromUsername("asha"));
        assertNull(JwtService.phoneFromUsername("123"));
        assertNull(JwtService.phoneFromUsername(null));
    }
}
