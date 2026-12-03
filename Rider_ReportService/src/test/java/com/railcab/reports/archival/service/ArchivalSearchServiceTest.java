package com.railcab.reports.archival.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import com.railcab.reports.archival.dto.ArchivalSearchRequest;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;

class ArchivalSearchServiceTest {

    private MongoTemplate hot;
    private MongoTemplate archive;
    private ColdStorageService cold;
    private ArchivalCorrectionService corrections;
    private ArchivalSearchService service;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        hot = mock(MongoTemplate.class);
        archive = mock(MongoTemplate.class);
        cold = mock(ColdStorageService.class);
        corrections = mock(ArchivalCorrectionService.class);
        ObjectProvider<MongoTemplate> hotProvider = mock(ObjectProvider.class);
        ObjectProvider<MongoTemplate> archiveProvider = mock(ObjectProvider.class);
        when(hotProvider.getIfAvailable()).thenReturn(hot);
        when(archiveProvider.getIfAvailable()).thenReturn(archive);
        service = new ArchivalSearchService(hotProvider, archiveProvider, cold, corrections);
        when(corrections.applyLatestCorrection(anyString(), anyString(), any(Document.class)))
                .thenAnswer(i -> i.getArgument(2));
    }

    private static ArchivalSearchRequest request(String field, String value) {
        ArchivalSearchRequest r = new ArchivalSearchRequest();
        r.setCollectionName("C001");
        r.setSearchField(field);
        r.setSearchValue(value);
        r.setIncludeWarm(false);
        return r;
    }

    private static Document doc(String id, String name) {
        return new Document("_id", id).append("name", name);
    }

    @Test
    void searchRequiresACollectionAndAField() {
        ArchivalSearchRequest noCollection = request("name", "x");
        noCollection.setCollectionName(" ");
        assertThatThrownBy(() -> service.search(noCollection)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(request(null, "x"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search(request(" ", "x"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void hotResultsAreTaggedAndPagedWithDefaults() {
        when(hot.count(any(Query.class), eq("C001"))).thenReturn(3L);
        when(hot.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(List.of(doc("1", "a"), doc("2", "b")));
        ArchivalSearchRequest req = request("name", null);
        req.setPage(-1);
        req.setSize(0);

        ArchivalSearchResponse response = service.search(req);

        assertThat(response.getTotal()).isEqualTo(3);
        assertThat(response.getPage()).isZero();
        assertThat(response.getSize()).isEqualTo(20);
        assertThat(response.getResults()).hasSize(2);
        assertThat(response.getResults().get(0)).containsEntry("_tier", "HOT");
        verify(archive, never()).count(any(Query.class), anyString());
    }

    @Test
    void idSearchesUseTheDocumentIdField() {
        when(hot.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(List.of());
        service.search(request("id", "1"));
        service.search(request("_id", "1"));
        assertThat(service.search(request("id", "1")).getResults()).isEmpty();
    }

    @Test
    void warmDocumentsAreMergedAndTheHotCopyWins() {
        when(hot.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(List.of(doc("1", "hot")));
        when(archive.count(any(Query.class), eq("C001"))).thenReturn(2L);
        when(archive.find(any(Query.class), eq(Document.class), eq("C001")))
                .thenReturn(List.of(doc("1", "warm"), doc("2", "warm-only"), new Document("name", "no id")));
        ArchivalSearchRequest req = request("name", "");
        req.setIncludeWarm(true);

        ArchivalSearchResponse response = service.search(req);

        assertThat(response.getResults()).hasSize(2);
        assertThat(response.getResults().get(0)).containsEntry("name", "hot").containsEntry("_tier", "HOT");
        assertThat(response.getResults().get(1)).containsEntry("name", "warm-only").containsEntry("_tier", "WARM");
        assertThat(response.getTotal()).isEqualTo(2);
    }

    @Test
    void manifestColdSearchReturnsReferencesUnlessHydrationIsRequested() {
        when(hot.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(List.of());
        Document manifest = new Document("collectionName", "C001").append("documentId", "9");
        when(archive.count(any(Query.class), eq("archival_manifest"))).thenReturn(1L);
        when(archive.find(any(Query.class), eq(Document.class), eq("archival_manifest"))).thenReturn(List.of(manifest));
        when(cold.fetchColdDocument("C001", "9")).thenReturn(Optional.of(doc("9", "from-s3")));
        ArchivalSearchRequest req = request("name", "x");
        req.setIncludeCold(true);

        ArchivalSearchResponse references = service.search(req);
        assertThat(references.getResults().get(0)).containsEntry("_coldRefOnly", true).containsEntry("_tier", "COLD");

        req.setHydrateCold(true);
        assertThat(service.search(req).getResults().get(0)).containsEntry("name", "from-s3");

        when(cold.fetchColdDocument("C001", "9")).thenReturn(Optional.empty());
        assertThat(service.search(req).getResults().get(0)).containsEntry("_id", "9");
    }

    @Test
    void fullS3OnlySearchScansTheKeysDirectly() {
        when(hot.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(List.of());
        when(cold.listColdKeys("C001", 5000)).thenReturn(List.of("k1", "k2", "k3"));
        when(cold.fetchColdDocumentByKey("k1")).thenReturn(Optional.of(doc("1", "Alpha")));
        when(cold.fetchColdDocumentByKey("k2")).thenReturn(Optional.empty());
        when(cold.fetchColdDocumentByKey("k3")).thenReturn(Optional.of(doc("3", "beta")));
        ArchivalSearchRequest req = request("name", "ALP");
        req.setIncludeCold(true);
        req.setColdSearchMode("full_s3_only");
        req.setColdScanLimit(null);

        ArchivalSearchResponse response = service.search(req);

        assertThat(response.getResults()).hasSize(1);
        assertThat(response.getResults().get(0)).containsEntry("_coldSearchMode", "FULL_S3_ONLY").containsEntry("_s3Key", "k1");
        assertThat(response.getTotal()).isEqualTo(1);

        req.setPage(5);
        assertThat(service.search(req).getResults()).isEmpty();
    }

    @Test
    void fullS3ScanSearchWalksTheManifestAndMatchesIdsAndFields() {
        when(hot.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(List.of());
        List<Document> manifests = List.of(new Document("documentId", "a1"), new Document("documentId", "b2"),
                new Document("documentId", "c3"));
        when(archive.find(any(Query.class), eq(Document.class), eq("archival_manifest"))).thenReturn(manifests);
        when(cold.fetchColdDocument("C001", "a1")).thenReturn(Optional.of(new Document("_id", "a1")));
        when(cold.fetchColdDocument("C001", "b2")).thenReturn(Optional.of(new Document("id", "xx")));
        when(cold.fetchColdDocument("C001", "c3")).thenReturn(Optional.empty());
        ArchivalSearchRequest req = request("_id", "A");
        req.setIncludeCold(true);
        req.setColdSearchMode("FULL_S3_SCAN");
        req.setColdScanLimit(10);

        ArchivalSearchResponse byId = service.search(req);
        assertThat(byId.getResults()).hasSize(1);
        assertThat(byId.getResults().get(0)).containsEntry("_coldSearchMode", "FULL_S3_SCAN");

        ArchivalSearchRequest byField = request("name", "zzz");
        byField.setIncludeCold(true);
        byField.setColdSearchMode("FULL_S3_SCAN");
        assertThat(service.search(byField).getResults()).isEmpty();
    }

    @Test
    void archivalMustBeEnabledForTheTiersTheRequestUses() {
        @SuppressWarnings("unchecked")
        ObjectProvider<MongoTemplate> none = mock(ObjectProvider.class);
        ArchivalSearchService disabled = new ArchivalSearchService(none, none, cold, corrections);
        assertThatThrownBy(() -> disabled.search(request("name", "x"))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("hot database");

        @SuppressWarnings("unchecked")
        ObjectProvider<MongoTemplate> hotOnly = mock(ObjectProvider.class);
        when(hotOnly.getIfAvailable()).thenReturn(hot);
        when(hot.find(any(Query.class), eq(Document.class), anyString())).thenReturn(List.of());
        ArchivalSearchService noArchive = new ArchivalSearchService(hotOnly, none, cold, corrections);
        ArchivalSearchRequest warm = request("name", "x");
        warm.setIncludeWarm(true);
        assertThatThrownBy(() -> noArchive.search(warm)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("archive database");
    }
}
