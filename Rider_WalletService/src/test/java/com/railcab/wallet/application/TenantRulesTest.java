package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Read/change rules for organization-owned configuration (commission rules, apps, reconciliation runs). */
class TenantRulesTest {

    private static final String PLATFORM = "default";

    @Test
    void ownAndSharedRecordsAreReadableOtherOrganizationsAreNot() {
        assertThat(TenantRules.canRead("org-a", "org-a", PLATFORM)).isTrue();
        assertThat(TenantRules.canRead(null, "org-a", PLATFORM)).isFalse();
        assertThat(TenantRules.canRead("org-b", "org-a", PLATFORM)).isFalse();
        assertThat(TenantRules.canRead(null, PLATFORM, PLATFORM)).isTrue();
        assertThat(TenantRules.canRead("", PLATFORM, PLATFORM)).isTrue();
        assertThat(TenantRules.canRead(null, null, PLATFORM)).isFalse();
        assertThat(TenantRules.canRead(null, "custom-default", "custom-default")).isTrue();
        assertThat(TenantRules.canRead(null, PLATFORM, "custom-default")).isFalse();
    }

    @Test
    void onlyThePlatformChangesSharedRecords() {
        assertThat(TenantRules.canChange(null, PLATFORM, PLATFORM)).isTrue();
        assertThat(TenantRules.canChange(null, "org-a", PLATFORM)).isFalse();
        assertThat(TenantRules.canChange("org-a", "org-a", PLATFORM)).isTrue();
        assertThat(TenantRules.canChange("org-a", PLATFORM, PLATFORM)).isFalse();
        assertThat(TenantRules.canChange("org-a", "org-b", PLATFORM)).isFalse();
    }

    @Test
    void requirePlatformRefusesEveryoneElse() {
        assertThatCode(() -> TenantRules.requirePlatform(PLATFORM, PLATFORM)).doesNotThrowAnyException();
        assertThatThrownBy(() -> TenantRules.requirePlatform("org-a", PLATFORM))
                .isInstanceOfSatisfying(WalletDomainException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(WalletErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> TenantRules.requirePlatform(null, PLATFORM)).isInstanceOf(WalletDomainException.class);
    }
}
