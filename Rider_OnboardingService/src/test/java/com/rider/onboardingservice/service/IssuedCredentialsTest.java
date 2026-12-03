package com.rider.onboardingservice.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IssuedCredentialsTest {

    @Test
    void credentialsAreHandedOutOnlyOnce() {
        IssuedCredentials store = new IssuedCredentials();
        store.remember("u1", "a@b.co", "Temp#123");

        IssuedCredentials.Issued issued = store.take("u1").orElseThrow();

        assertEquals("a@b.co", issued.loginEmail());
        assertEquals("Temp#123", issued.temporaryPassword());
        assertTrue(store.take("u1").isEmpty());
    }

    @Test
    void nothingIsKeptWithoutAUserOrPassword() {
        IssuedCredentials store = new IssuedCredentials();
        store.remember(null, "a@b.co", "x");
        store.remember("u1", "a@b.co", null);
        store.remember("u2", "a@b.co", "  ");

        assertTrue(store.take(null).isEmpty());
        assertTrue(store.take("u1").isEmpty());
        assertTrue(store.take("u2").isEmpty());
        assertTrue(store.take("unknown").isEmpty());
    }
}
