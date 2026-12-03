package com.railcab.searchsync.adapter.out.elasticsearch;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.searchsync.application.mapping.SlotDocumentAssembler;
import com.railcab.searchsync.domain.document.SearchDocument;
import com.railcab.searchsync.support.EsTestSupport;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The stored JSON is what Rider_SearchAPI's Spring Data converter would store for the same document. */
class SpringDataDocumentSerializerTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant NOW = Instant.parse("2026-07-01T10:00:00Z");
    private final SpringDataDocumentSerializer serializer = EsTestSupport.serializer();

    private static SearchDocument sample() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ownerKey", "org-1");
        payload.put("text1", "Asha K");
        payload.put("text10", "d1,d2");
        payload.put("amount1", 12.5);
        payload.put("number1", 2048L);
        payload.put("date1", "2026-01-02T03:04:05Z");
        payload.put("datetime2", "2026-01-02T03:04:05.250Z");
        return SlotDocumentAssembler.assemble("DOCUMENT", "doc-1", payload, NOW);
    }

    @Test
    void theIndexJsonCarriesTheSameFieldsAndTypesAsTheEventPath() throws Exception {
        JsonNode json = JSON.readTree(serializer.toIndexJson(sample()));
        assertThat(json.path("model").asText()).isEqualTo("DOCUMENT");
        assertThat(json.path("modelKey").asText()).isEqualTo("doc-1");
        assertThat(json.path("ownerKey").asText()).isEqualTo("org-1");
        assertThat(json.path("text1").asText()).isEqualTo("Asha K");
        assertThat(json.path("text10").asText()).isEqualTo("d1,d2");
        assertThat(json.path("amount1").isNumber()).isTrue();
        assertThat(json.path("amount1").asDouble()).isEqualTo(12.5);
        assertThat(json.path("number1").isIntegralNumber()).isTrue();
        assertThat(json.path("number1").asLong()).isEqualTo(2048L);
        assertThat(Instant.parse(json.path("date1").asText())).isEqualTo(Instant.parse("2026-01-02T03:04:05Z"));
        assertThat(Instant.parse(json.path("datetime2").asText())).isEqualTo(Instant.parse("2026-01-02T03:04:05.250Z"));
        assertThat(Instant.parse(json.path("createdAt").asText())).isEqualTo(NOW);
        assertThat(Instant.parse(json.path("updatedAt").asText())).isEqualTo(NOW);
        assertThat(json.has("text2")).as("unset slots are not written").isFalse();
        assertThat(json.has("number2")).isFalse();
    }

    @Test
    void theTypeHintIsTheClassNameSearchApiWritesSoItsDocumentsReadBackAsItsOwnType() throws Exception {
        JsonNode json = JSON.readTree(serializer.toIndexJson(sample()));
        assertThat(json.path("_class").asText()).isEqualTo("com.railcab.search.provider.elasticsearch.ElasticsearchDocument");
    }

    @Test
    void theJsonOnlyContainsFieldsOfTheSearchDocumentShape() throws Exception {
        JsonNode json = JSON.readTree(serializer.toIndexJson(sample()));
        List<String> allowed = new java.util.ArrayList<>(List.of("id", "_class", "model", "modelKey", "ownerKey", "tenantId", "createdAt", "updatedAt"));
        for (int i = 1; i <= 15; i++) {
            allowed.add("text" + i);
        }
        for (int i = 1; i <= 5; i++) {
            allowed.addAll(List.of("amount" + i, "number" + i, "date" + i, "datetime" + i));
        }
        json.fieldNames().forEachRemaining(field -> assertThat(allowed).contains(field));
    }

    @Test
    void aMergeBodyClearsMappedSlotsThatHaveNoValue() throws Exception {
        JsonNode json = JSON.readTree(serializer.toMergeJson(sample(), List.of("ownerKey", "text1", "text2", "text10")));
        assertThat(json.path("text1").asText()).isEqualTo("Asha K");
        assertThat(json.has("text2")).isTrue();
        assertThat(json.path("text2").isNull()).isTrue();
        assertThat(json.has("text9")).as("a slot the job does not map is left alone").isFalse();
    }

    @Test
    void anOwnerKeyThatIsAbsentIsExplicitlyClearedInAMerge() throws Exception {
        SearchDocument noOwner = SlotDocumentAssembler.assemble("USER", "u1", Map.of("text1", "x"), NOW);
        JsonNode json = JSON.readTree(serializer.toMergeJson(noOwner, List.of("ownerKey", "text1")));
        assertThat(json.has("ownerKey")).isTrue();
        assertThat(json.path("ownerKey").asText()).isEqualTo("default");
        assertThat(json.path("tenantId").asText()).isEqualTo("default");
    }
}
