package com.railcab.reports.archival.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import com.railcab.reports.archival.dto.ArchivalCorrectionResponse;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;

class ArchivalCorrectionServiceTest {

    private MongoTemplate archive;
    private ArchivalRetrievalService retrieval;
    private ObjectProvider<MongoTemplate> provider;
    private ArchivalCorrectionService service;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        archive = mock(MongoTemplate.class);
        retrieval = mock(ArchivalRetrievalService.class);
        provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(archive);
        service = new ArchivalCorrectionService(provider, retrieval);
    }

    private static ArchivalCorrectionRequest request() {
        ArchivalCorrectionRequest request = new ArchivalCorrectionRequest();
        request.setCollectionName("reports");
        request.setId("r1");
        request.setCorrectedFields(Map.of("status", "FIXED"));
        request.setReason("typo");
        return request;
    }

    private static ArchivalRetrieveResponse source(ArchivalTier tier) {
        return ArchivalRetrieveResponse.builder().collectionName("reports").id("r1").tier(tier).build();
    }

    @Test
    void correctionsOfWarmDataAreVersionedAndAttributed() {
        when(retrieval.retrieveById("reports", "r1")).thenReturn(source(ArchivalTier.WARM));
        when(archive.findOne(any(Query.class), eq(Document.class), eq("archival_corrections")))
                .thenReturn(new Document("correctionVersion", 4));

        ArchivalCorrectionResponse response = service.createCorrection(request(), "alice");

        assertThat(response.getCorrectionVersion()).isEqualTo(5);
        assertThat(response.getCorrectedBy()).isEqualTo("alice");
        assertThat(response.getTierAtCorrection()).isEqualTo(ArchivalTier.WARM);
        ArgumentCaptor<Document> saved = ArgumentCaptor.forClass(Document.class);
        verify(archive).save(saved.capture(), eq("archival_corrections"));
        assertThat(saved.getValue().get("documentId")).isEqualTo("r1");
        assertThat(saved.getValue().get("active")).isEqualTo(true);
        assertThat(saved.getValue().get("correctedFields")).isEqualTo(Map.of("status", "FIXED"));
    }

    @Test
    void theFirstCorrectionStartsAtVersionOne() {
        when(retrieval.retrieveById("reports", "r1")).thenReturn(source(ArchivalTier.COLD));
        when(archive.findOne(any(Query.class), eq(Document.class), any(String.class))).thenReturn(null);
        assertThat(service.createCorrection(request(), "a").getCorrectionVersion()).isEqualTo(1);

        when(archive.findOne(any(Query.class), eq(Document.class), any(String.class))).thenReturn(new Document());
        assertThat(service.createCorrection(request(), "a").getCorrectionVersion()).isEqualTo(1);
    }

    @Test
    void hotMissingAndInvalidSourcesAreRejectedWithoutWriting() {
        when(retrieval.retrieveById("reports", "r1")).thenReturn(source(ArchivalTier.HOT));
        assertThatThrownBy(() -> service.createCorrection(request(), "a")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("HOT");

        when(retrieval.retrieveById("reports", "r1")).thenReturn(source(ArchivalTier.NOT_FOUND));
        assertThatThrownBy(() -> service.createCorrection(request(), "a")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");

        ArchivalCorrectionRequest noCollection = request();
        noCollection.setCollectionName(" ");
        ArchivalCorrectionRequest noId = request();
        noId.setId(null);
        ArchivalCorrectionRequest noFields = request();
        noFields.setCorrectedFields(Map.of());
        for (ArchivalCorrectionRequest invalid : List.of(noCollection, noId, noFields)) {
            assertThatThrownBy(() -> service.createCorrection(invalid, "a"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        verify(archive, never()).save(any(Document.class), any(String.class));
    }

    @Test
    void historyIsReadNewestFirst() {
        when(archive.find(any(Query.class), eq(Document.class), eq("archival_corrections")))
                .thenReturn(List.of(new Document("correctionVersion", 2), new Document("correctionVersion", 1)));

        List<Document> history = service.getCorrectionHistory("reports", "r1");

        assertThat(history).hasSize(2);
        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(archive).find(query.capture(), eq(Document.class), eq("archival_corrections"));
        assertThat(query.getValue().getSortObject().toJson()).contains("correctionVersion").contains("-1");
    }

    @Test
    void theLatestActiveCorrectionIsOverlaidOnTheSource() {
        Map<String, Object> fields = new HashMap<>();
        fields.put("status", "FIXED");
        fields.put(null, "ignored");
        Document correction = new Document("correctedFields", fields).append("correctionVersion", 3)
                .append("correctedBy", "alice");
        when(archive.findOne(any(Query.class), eq(Document.class), eq("archival_corrections"))).thenReturn(correction);

        Document merged = service.applyLatestCorrection("reports", "r1", new Document("status", "OLD").append("k", 1));

        assertThat(merged.get("status")).isEqualTo("FIXED");
        assertThat(merged.get("k")).isEqualTo(1);
        assertThat(merged.get("_correctionVersion")).isEqualTo(3);
        assertThat(merged.get("_correctedBy")).isEqualTo("alice");
    }

    @Test
    void sourcesWithoutAUsableCorrectionAreReturnedUnchanged() {
        Document source = new Document("status", "OLD");
        when(archive.findOne(any(Query.class), eq(Document.class), any(String.class))).thenReturn(null);
        assertThat(service.applyLatestCorrection("reports", "r1", source)).isSameAs(source).containsEntry("status", "OLD");

        when(archive.findOne(any(Query.class), eq(Document.class), any(String.class)))
                .thenReturn(new Document("correctedFields", "not-a-map"));
        assertThat(service.applyLatestCorrection("reports", "r1", source)).doesNotContainKey("_correctionVersion");
    }

    @Test
    void aDisabledArchiveFailsWithAClearMessage() {
        when(provider.getIfAvailable()).thenReturn(null);

        assertThatThrownBy(() -> service.getCorrectionHistory("reports", "r1")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Archival is disabled");
    }
}
