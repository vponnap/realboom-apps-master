package com.railcab.searchsync.application.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.domain.document.SearchDocument;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Pins the port of Rider_SearchAPI's SearchDocumentAssembler: same id scheme and coercions. */
class SlotDocumentAssemblerTest {

    private static final Instant NOW = Instant.parse("2026-07-01T10:00:00Z");

    @Test
    void idIsTheLowerCasedModelAndTheKey() {
        SearchDocument doc = SlotDocumentAssembler.assemble("USER", "6620ab", Map.of(), NOW);
        assertThat(doc.id()).isEqualTo("user:6620ab");
        assertThat(doc.model()).isEqualTo("USER");
        assertThat(doc.modelKey()).isEqualTo("6620ab");
        assertThat(SlotDocumentAssembler.assemble("NOTIFICATION_TEMPLATE", "k", Map.of(), NOW).id()).isEqualTo("notification_template:k");
    }

    @Test
    void createdAtComesFromThePayloadOtherwiseNowAndUpdatedAtIsAlwaysNow() {
        assertThat(SlotDocumentAssembler.assemble("USER", "k", Map.of(), NOW).createdAt()).isEqualTo(NOW);
        SearchDocument withCreated = SlotDocumentAssembler.assemble("USER", "k", Map.of("createdAt", "2020-01-02T03:04:05Z"), NOW);
        assertThat(withCreated.createdAt()).isEqualTo(Instant.parse("2020-01-02T03:04:05Z"));
        assertThat(withCreated.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void slotsAreCoercedByKind() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ownerKey", "org-1");
        payload.put("text1", 42);
        payload.put("text2", true);
        payload.put("amount1", "12.5");
        payload.put("number1", 7);
        payload.put("number2", "9");
        payload.put("date1", "2026-01-01T00:00:00Z");
        payload.put("datetime1", 1_700_000_000_000L);
        SearchDocument doc = SlotDocumentAssembler.assemble("DOCUMENT", "d1", payload, NOW);
        assertThat(doc.ownerKey()).isEqualTo("org-1");
        assertThat(doc.slots()).containsEntry("text1", "42").containsEntry("text2", "true").containsEntry("amount1", 12.5)
                .containsEntry("number1", 7L).containsEntry("number2", 9L)
                .containsEntry("date1", Instant.parse("2026-01-01T00:00:00Z"))
                .containsEntry("datetime1", Instant.ofEpochMilli(1_700_000_000_000L));
    }

    @Test
    void nullsAreOmittedAndBadValuesFail() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("text1", null);
        assertThat(SlotDocumentAssembler.assemble("USER", "k", payload, NOW).slots()).isEmpty();
        assertThatThrownBy(() -> SlotDocumentAssembler.assemble("USER", "k", Map.of("number1", "x"), NOW))
                .isInstanceOf(NumberFormatException.class);
        assertThatThrownBy(() -> SlotDocumentAssembler.assemble("USER", "k", Map.of("date1", "yesterday"), NOW))
                .isInstanceOf(java.time.format.DateTimeParseException.class);
    }
}
