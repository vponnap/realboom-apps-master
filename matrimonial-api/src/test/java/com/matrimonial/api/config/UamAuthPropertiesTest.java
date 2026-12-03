package com.matrimonial.api.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UamAuthPropertiesTest {

    private static final String APP = "PASUPU_KUMKUMA_MATRIMONY_APP";

    @Test
    void theDefaultIsTheCatalogueCodeOfThisApplication() {
        UamAuthProperties properties = new UamAuthProperties();
        assertThat(properties.applicationCodes()).containsExactly(APP);
        assertThat(properties.primaryApplicationCode()).isEqualTo(APP);
    }

    @Test
    void aBlankListFallsBackToTheCatalogueCode() {
        UamAuthProperties properties = new UamAuthProperties();
        properties.setApplicationCode(" , ");
        assertThat(properties.applicationCodes()).isEmpty();
        assertThat(properties.primaryApplicationCode()).isEqualTo(APP);
    }

    @Test
    void severalApplicationCodesMayBeAccepted() {
        UamAuthProperties properties = new UamAuthProperties();
        properties.setApplicationCode(APP + ", OTHER_APP");
        assertThat(properties.applicationCodes()).containsExactly(APP, "OTHER_APP");
        assertThat(properties.primaryApplicationCode()).isEqualTo(APP);
    }

    @Test
    void anOrganizationsAdministratorRoleCountsAsOperationsStaff() {
        UamAuthProperties properties = new UamAuthProperties();
        assertThat(properties.isOpsRole("REALBOOM_CODE_ADMIN")).isTrue();
        assertThat(properties.isOpsRole("HEUR_GWY_ADMIN")).isTrue();
        assertThat(properties.isOpsRole("super_admin")).isTrue();
        assertThat(properties.isOpsRole("AGENT")).isFalse();
        assertThat(properties.isOpsRole("CUSTOMER")).isFalse();
    }

    @Test
    void theProfileCodeIsUsedOnlyWhenItIsAnAcceptedCode() {
        UamAuthProperties properties = new UamAuthProperties();
        properties.setApplicationCode(APP + ",OTHER_APP");

        assertThat(properties.resolveApplicationCode("other_app")).isEqualTo("OTHER_APP");
        assertThat(properties.resolveApplicationCode("MATRIMONY")).isEqualTo(APP);
        assertThat(properties.resolveApplicationCode(null)).isEqualTo(APP);
        assertThat(properties.resolveApplicationCode(" ")).isEqualTo(APP);
    }
}
