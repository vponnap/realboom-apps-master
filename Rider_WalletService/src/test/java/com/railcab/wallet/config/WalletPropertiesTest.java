package com.railcab.wallet.config;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalletPropertiesTest {

    private static WalletProperties empty() {
        return new WalletProperties(null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    @Test
    void lockTimeoutDefaultsToFiveSecondsAndIsValidated() {
        assertEquals(Duration.ofSeconds(5), empty().posting().lockTimeout());
        assertEquals(Duration.ofMillis(250), new WalletProperties.Posting(Duration.ofMillis(250)).lockTimeout());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new WalletProperties.Posting(Duration.ZERO));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new WalletProperties.Posting(Duration.ofSeconds(-1)));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new WalletProperties.Posting(Duration.ofMinutes(6)));
    }

    @Test
    void everyMissingSectionGetsSafeDefaults() {
        WalletProperties p = empty();
        assertFalse(p.purchaseEnabled());
        assertEquals("default", p.defaultTenant());
        assertEquals(BigDecimal.ONE, p.creditInrValue());
        assertEquals(5, p.lookupMaxResults());
        assertEquals(Duration.ofMinutes(10), p.schedulerLease());
        assertEquals(new BigDecimal("100000.00"), p.limits().maxPerLoad());
        assertEquals(new BigDecimal("500000.00"), p.limits().maxDailyLoadPerAgent());
        assertEquals(new BigDecimal("100000.00"), p.limits().maxPerConsume());
        assertEquals(1800L, p.limits().holdTtlSeconds());
        assertEquals(86400L, p.limits().maxHoldTtlSeconds());
        assertEquals(60_000L, p.holds().expiryIntervalMs());
        assertEquals(100, p.holds().expiryBatchSize());
        assertTrue(p.outbox().relayEnabled());
        assertEquals(5_000L, p.outbox().relayIntervalMs());
        assertEquals(100, p.outbox().batchSize());
        assertEquals(20, p.outbox().maxAttempts());
        assertEquals("0 30 2 * * *", p.reconciliation().cron());
        assertEquals("", p.uam().baseUrl());
        assertEquals(Duration.ofSeconds(3), p.uam().callTimeout());
        assertEquals(2, p.uam().maxAttempts());
        assertTrue(p.jobs().enabled());
    }

    @Test
    void explicitValuesWinAndTextIsNormalised() {
        WalletProperties p = new WalletProperties(new WalletProperties.Auth("s"),
                new WalletProperties.Limits(BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ONE, 5L, 6L),
                new WalletProperties.Holds(1L, 2), new WalletProperties.Outbox(false, 3L, 4, 5),
                new WalletProperties.Reconciliation("0 0 1 * * *"),
                new WalletProperties.Uam("  http://uam ", Duration.ofSeconds(1), 4), new WalletProperties.Jobs(false),
                true, "org", new BigDecimal("2"), 9, Duration.ofSeconds(30),
                new WalletProperties.Posting(Duration.ofSeconds(2)));
        assertEquals(Duration.ofSeconds(2), p.posting().lockTimeout());
        assertTrue(p.purchaseEnabled());
        assertEquals("org", p.defaultTenant());
        assertEquals(BigDecimal.TEN, p.limits().maxPerLoad());
        assertEquals(5L, p.limits().holdTtlSeconds());
        assertFalse(p.outbox().relayEnabled());
        assertEquals(4, p.outbox().batchSize());
        assertEquals("0 0 1 * * *", p.reconciliation().cron());
        assertEquals("http://uam", p.uam().baseUrl());
        assertFalse(p.jobs().enabled());
        assertEquals(9, p.lookupMaxResults());
        assertEquals("s", p.auth().jwtSecret());
    }

    @Test
    void blankTenantAndCronFallBack() {
        WalletProperties p = new WalletProperties(null, null, null, null, new WalletProperties.Reconciliation(" "), null,
                null, true, "  ", null, null, null, null);
        assertEquals("default", p.defaultTenant());
        assertEquals("0 30 2 * * *", p.reconciliation().cron());
    }
}
