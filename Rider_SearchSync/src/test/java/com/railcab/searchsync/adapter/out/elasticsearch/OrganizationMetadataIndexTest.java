package com.railcab.searchsync.adapter.out.elasticsearch;

import com.railcab.searchsync.application.mapping.SlotDocumentAssembler;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.support.EsTestSupport;
import com.railcab.searchsync.support.FakeElasticsearchServer;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class OrganizationMetadataIndexTest {
    @Test
    void bulkWriterPersistsTenantMetadataAndUpgradesAnExistingIndexMapping() throws Exception {
        try (var server = new FakeElasticsearchServer()) {
            server.index("railcab-search"); // An index created before tenantId existed.
            var gateway = EsTestSupport.gateway(server.url());
            var document = SlotDocumentAssembler.assemble("ROLE", "1", Map.of("tenantId", "org-a"), Instant.now());
            String json = EsTestSupport.serializer().toIndexJson(document);
            gateway.bulk("railcab-search", List.of(new BulkAction(BulkAction.Type.INDEX, document.id(), json, json.length())));

            assertThat(server.index("railcab-search").get("role:1")).containsEntry("tenantId", "org-a").containsEntry("ownerKey", "org-a");
            assertThat(server.mappingBodies.get("railcab-search").path("properties").path("tenantId").path("type").asText())
                    .isEqualTo("keyword");
            String merge = EsTestSupport.serializer().toMergeJson(document, List.of("ownerKey"));
            assertThat(merge).contains("\"tenantId\":\"org-a\"");
        }
    }
}
