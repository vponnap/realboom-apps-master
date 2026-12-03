package com.railcab.searchsync.application.mapping;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class OrganizationMetadataTest {
    private static final Instant NOW = Instant.parse("2026-11-11T12:00:00Z");

    @Test
    void sourceTenantIsStoredAndUsedAsTheOrganizationPartition() {
        var document = SlotDocumentAssembler.assemble("ROLE", "1", Map.of("tenantId", "org-a"), NOW);
        assertThat(document.tenantId()).isEqualTo("org-a");
        assertThat(document.ownerKey()).isEqualTo("org-a");
        assertThat(SlotDocumentAssembler.assemble("ROLE", "2", Map.of("ownerKey", "org-b"), NOW).tenantId()).isEqualTo("org-b");
    }

    @Test
    void legacyOrganizationRecordsBelongToDefault() {
        var document = SlotDocumentAssembler.assemble("ROLE", "1", Map.of(), NOW);
        assertThat(document.tenantId()).isEqualTo("default");
        assertThat(document.ownerKey()).isEqualTo("default");
    }

    @Test
    void perUserOwnersRemainDistinctFromOrganizationMetadata() {
        var document = SlotDocumentAssembler.assemble("MATRIMONY_PROFILE", "1", Map.of("ownerKey", "user-1"), NOW);
        assertThat(document.tenantId()).isNull();
        assertThat(document.ownerKey()).isEqualTo("user-1");
    }

    @Test
    void explicitJobOwnershipIsHonoredForConfigurableModels() {
        var document = SlotDocumentAssembler.assemble("GROUP", "1", Map.of("ownerKey", "org-a"), NOW, true);
        assertThat(document.tenantId()).isEqualTo("org-a");
    }

    @Test
    void conflictingOrganizationMetadataCannotBeIndexed() {
        assertThatThrownBy(() -> SlotDocumentAssembler.assemble("ROLE", "1", Map.of("tenantId", "org-a", "ownerKey", "org-b"), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
