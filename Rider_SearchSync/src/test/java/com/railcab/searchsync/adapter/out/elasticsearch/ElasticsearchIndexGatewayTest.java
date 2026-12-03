package com.railcab.searchsync.adapter.out.elasticsearch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.searchsync.application.sync.BulkSizing;
import com.railcab.searchsync.domain.error.FatalIndexException;
import com.railcab.searchsync.domain.error.TransientIndexException;
import com.railcab.searchsync.domain.index.BulkAction;
import com.railcab.searchsync.domain.index.BulkOutcome;
import com.railcab.searchsync.domain.index.ScannedDocument;
import com.railcab.searchsync.support.EsTestSupport;
import com.railcab.searchsync.support.FakeElasticsearchServer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The gateway against a local HTTP stub, with the real Elasticsearch Java client and Spring Data index operations. */
class ElasticsearchIndexGatewayTest {

    private FakeElasticsearchServer es;
    private ElasticsearchIndexGateway gateway;

    @BeforeEach
    void start() throws Exception {
        es = new FakeElasticsearchServer();
        gateway = EsTestSupport.gateway(es.url());
    }

    @AfterEach
    void stop() {
        es.close();
    }

    private static BulkAction index(String id, String json) {
        return new BulkAction(BulkAction.Type.INDEX, id, json, BulkSizing.bytesOf(BulkAction.Type.INDEX, "railcab-search", id, json));
    }

    @Test
    void createsTheIndexWithTheSearchApiMapping() {
        assertThat(gateway.exists("railcab-search")).isFalse();
        gateway.create("railcab-search", -1, -1);
        assertThat(gateway.exists("railcab-search")).isTrue();
        assertThat(gateway.concreteIndices("railcab-search")).containsExactly("railcab-search");
        JsonNode body = es.createdBodies.get("railcab-search");
        JsonNode props = body.path("mappings").path("properties");
        assertThat(props.path("model").path("type").asText()).isEqualTo("keyword");
        assertThat(props.path("modelKey").path("type").asText()).isEqualTo("keyword");
        assertThat(props.path("ownerKey").path("type").asText()).isEqualTo("keyword");
        assertThat(props.path("text1").path("type").asText()).isEqualTo("text");
        assertThat(props.path("text1").path("fields").path("keyword").path("type").asText()).isEqualTo("keyword");
        assertThat(props.path("text15").path("fields").path("keyword").path("type").asText()).isEqualTo("keyword");
        assertThat(props.path("amount3").path("type").asText()).isEqualTo("double");
        assertThat(props.path("number5").path("type").asText()).isEqualTo("long");
        assertThat(props.path("date2").path("type").asText()).isEqualTo("date");
        assertThat(props.path("datetime5").path("type").asText()).isEqualTo("date");
        assertThat(props.path("createdAt").path("type").asText()).isEqualTo("date");
        assertThat(props.path("updatedAt").path("type").asText()).isEqualTo("date");
        assertThat(body.path("settings").isMissingNode() || body.path("settings").isEmpty()).isTrue();
    }

    @Test
    void shardsAndReplicasAreOnlySentWhenConfigured() {
        gateway.create("with-settings", 2, 0);
        assertThat(es.createdBodies.get("with-settings").toString()).contains("number_of_shards").contains("number_of_replicas");
    }

    @Test
    void bulkIndexMergeAndDeleteAreApplied() {
        gateway.create("railcab-search", -1, -1);
        BulkOutcome first = gateway.bulk("railcab-search", List.of(
                index("user:u1", "{\"model\":\"USER\",\"modelKey\":\"u1\",\"text1\":\"Asha\",\"text9\":\"APPS\"}"),
                index("user:u2", "{\"model\":\"USER\",\"modelKey\":\"u2\"}")));
        assertThat(first.failures()).isEmpty();
        gateway.bulk("railcab-search", List.of(
                new BulkAction(BulkAction.Type.MERGE, "user:u1", "{\"text1\":\"Asha K\",\"text2\":null}", 10)));
        assertThat(es.index("railcab-search").get("user:u1")).containsEntry("text1", "Asha K").containsEntry("text9", "APPS")
                .doesNotContainKey("text2");
        BulkOutcome deleted = gateway.bulk("railcab-search", List.of(
                new BulkAction(BulkAction.Type.DELETE, "user:u2", null, 10),
                new BulkAction(BulkAction.Type.DELETE, "user:missing", null, 10)));
        assertThat(deleted.failures()).as("deleting what is gone is not a failure").isEmpty();
        assertThat(es.index("railcab-search")).containsOnlyKeys("user:u1");
    }

    @Test
    void itemFailuresAreReportedWithTheirStatus() {
        gateway.create("railcab-search", -1, -1);
        es.itemStatuses.put("user:bad", 400);
        es.itemStatuses.put("user:busy", 429);
        BulkOutcome outcome = gateway.bulk("railcab-search", List.of(
                index("user:ok", "{\"model\":\"USER\",\"modelKey\":\"ok\"}"),
                index("user:bad", "{\"model\":\"USER\",\"modelKey\":\"bad\"}"),
                index("user:busy", "{\"model\":\"USER\",\"modelKey\":\"busy\"}")));
        assertThat(outcome.failures()).extracting(BulkOutcome.ItemFailure::id, BulkOutcome.ItemFailure::status)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("user:bad", 400),
                        org.assertj.core.groups.Tuple.tuple("user:busy", 429));
        assertThat(es.index("railcab-search")).containsOnlyKeys("user:ok");
    }

    @Test
    void requestLevelStatusesAreClassifiedAsTransientOrFatal() {
        gateway.create("railcab-search", -1, -1);
        for (int status : new int[] {429, 503}) {
            es.bulkStatuses.add(status);
            assertThatThrownBy(() -> gateway.bulk("railcab-search", List.of(index("user:a", "{}"))))
                    .as("" + status).isInstanceOf(TransientIndexException.class);
        }
        for (int status : new int[] {400, 401, 403}) {
            es.bulkStatuses.add(status);
            assertThatThrownBy(() -> gateway.bulk("railcab-search", List.of(index("user:a", "{}"))))
                    .as("" + status).isInstanceOf(FatalIndexException.class);
        }
    }

    @Test
    void anUnreachableServerIsTransient() {
        ElasticsearchIndexGateway down = EsTestSupport.gateway("http://127.0.0.1:1");
        assertThatThrownBy(() -> down.bulk("railcab-search", List.of(index("user:a", "{}")))).isInstanceOf(TransientIndexException.class);
    }

    @Test
    void countScanAndSourcesFilterByModelAndOwner() {
        gateway.create("railcab-search", -1, -1);
        List<BulkAction> actions = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            actions.add(index("user:u" + i, "{\"model\":\"USER\",\"modelKey\":\"u" + i + "\",\"ownerKey\":\"" + (i <= 3 ? "o1" : "o2") + "\"}"));
        }
        actions.add(index("role:r1", "{\"model\":\"ROLE\",\"modelKey\":\"r1\",\"ownerKey\":\"o1\"}"));
        gateway.bulk("railcab-search", actions);
        assertThat(gateway.count("railcab-search", "USER", null)).isEqualTo(5);
        assertThat(gateway.count("railcab-search", "USER", "o1")).isEqualTo(3);
        assertThat(gateway.count("railcab-search", "ROLE", "o2")).isZero();

        List<ScannedDocument> first = gateway.scan("railcab-search", "USER", null, null, 2);
        assertThat(first).extracting(ScannedDocument::modelKey).containsExactly("u1", "u2");
        List<ScannedDocument> next = gateway.scan("railcab-search", "USER", null, "u2", 10);
        assertThat(next).extracting(ScannedDocument::modelKey).containsExactly("u3", "u4", "u5");
        assertThat(gateway.scan("railcab-search", "USER", "o2", null, 10)).extracting(ScannedDocument::id)
                .containsExactly("user:u4", "user:u5");
        assertThat(next.get(0)).isEqualTo(new ScannedDocument("user:u3", "USER", "u3", "o1"));

        Map<String, Map<String, Object>> sources = gateway.sources("railcab-search", List.of("user:u1", "user:none"));
        assertThat(sources).containsOnlyKeys("user:u1");
        assertThat(sources.get("user:u1")).containsEntry("ownerKey", "o1");
    }
}
