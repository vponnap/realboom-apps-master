package com.rider.pricingservice.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtPropertiesAndPrincipalTest {

    @Test
    void missingOrBlankSecretFailsFast() {
        assertThatThrownBy(() -> new JwtProperties(null, 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtProperties("  ", 1)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtProperties("short", 1)).hasMessageContaining("32");
    }

    @Test
    void nonPositiveExpiryDefaultsToThirtyDays() {
        assertThat(new JwtProperties("x".repeat(32), 0).expiryDays()).isEqualTo(30);
        assertThat(new JwtProperties("x".repeat(32), 7).expiryDays()).isEqualTo(7);
    }

    @Test
    void principalRoleHelpers() {
        assertThat(new AuthPrincipal("u", "CUSTOMER").isCustomer()).isTrue();
        assertThat(new AuthPrincipal("u", "DRIVER").isDriver()).isTrue();
        assertThat(new AuthPrincipal("u", "SERVICE", "org").isService()).isTrue();
        AuthPrincipal admin = new AuthPrincipal("u", "ADMIN");
        assertThat(admin.isCustomer() || admin.isDriver() || admin.isService()).isFalse();
        assertThat(admin.tenantId()).isNull();
    }
}
