package com.rider.customerservice.security;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OrganizationRowChooserTest {

    private record Row(String id, String tenant) {
    }

    private static final List<Row> ROWS = List.of(new Row("b", "org-b"), new Row("n", null), new Row("a", "org-a"));

    private static String pick(TenantAccess.Scope scope, List<Row> rows) {
        return OrganizationRowChooser.choose(rows, Row::tenant, scope).map(Row::id).orElse(null);
    }

    @Test
    void organizationCallerGetsOwnRowThenUnownedNeverAnotherOrganizations() {
        assertThat(pick(new TenantAccess.Scope(false, "org-a"), ROWS)).isEqualTo("a");
        assertThat(pick(new TenantAccess.Scope(false, "org-a"), List.of(new Row("b", "org-b"), new Row("n", null)))).isEqualTo("n");
        assertThat(pick(new TenantAccess.Scope(false, "org-a"), List.of(new Row("b", "org-b")))).isNull();
    }

    @Test
    void userWithoutOrganizationSeesOnlyUnownedRows() {
        assertThat(pick(new TenantAccess.Scope(false, null), ROWS)).isEqualTo("n");
        assertThat(pick(new TenantAccess.Scope(false, null), List.of(new Row("a", "org-a")))).isNull();
    }

    @Test
    void unrestrictedCallerGetsUnownedElseOldestWithoutThrowing() {
        assertThat(pick(new TenantAccess.Scope(true, null), ROWS)).isEqualTo("n");
        assertThat(pick(new TenantAccess.Scope(true, null), List.of(new Row("b", "org-b"), new Row("a", "org-a")))).isEqualTo("b");
    }
}
