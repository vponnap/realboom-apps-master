package com.railcab.reports.archival.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import com.railcab.reports.archival.config.ArchivalProperties;
import com.railcab.reports.archival.model.ArchivalExecutionResult;

class MongoArchivalServiceTest {

    private MongoTemplate hot;
    private MongoTemplate archive;
    private ColdStorageService cold;
    private ArchivalProperties properties;
    private MongoArchivalService service;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        hot = mock(MongoTemplate.class);
        archive = mock(MongoTemplate.class);
        cold = mock(ColdStorageService.class);
        ObjectProvider<MongoTemplate> hotProvider = mock(ObjectProvider.class);
        ObjectProvider<MongoTemplate> archiveProvider = mock(ObjectProvider.class);
        when(hotProvider.getIfAvailable()).thenReturn(hot);
        when(archiveProvider.getIfAvailable()).thenReturn(archive);
        properties = new ArchivalProperties();
        properties.setEnabled(true);
        properties.setBatchSize(2);
        properties.setHotRetentionDays(30);
        properties.setWarmRetentionDays(90);
        service = new MongoArchivalService(hotProvider, archiveProvider, properties, cold);
    }

    private static ArchivalProperties.CollectionPolicy policy(String name, String dateField) {
        ArchivalProperties.CollectionPolicy p = new ArchivalProperties.CollectionPolicy();
        p.setName(name);
        p.setDateField(dateField);
        return p;
    }

    private static Document doc(String id) {
        return new Document("_id", id);
    }

    @Test
    void aDisabledOrEmptyConfigurationSkipsTheRun() {
        properties.setEnabled(false);
        ArchivalExecutionResult disabled = service.runArchivalNow();
        assertThat(disabled.isSkipped()).isTrue();
        assertThat(disabled.getMessage()).contains("disabled");

        properties.setEnabled(true);
        ArchivalExecutionResult empty = service.runArchivalNow();
        assertThat(empty.isSkipped()).isTrue();
        assertThat(empty.getMessage()).contains("No archival collections");

        properties.setCollections(null);
        assertThat(service.runArchivalNow().isSkipped()).isTrue();
    }

    @Test
    void hotRecordsMoveToWarmInBatchesAndAreRemovedOnlyAfterTheyAreSaved() {
        ArchivalProperties.CollectionPolicy p = policy("C001", "createdAt");
        p.setWarmToColdEnabled(false);
        properties.setCollections(List.of(p, policy(null, "x"), policy("C002", null)));
        when(hot.find(any(Query.class), eq(Document.class), eq("C001")))
                .thenReturn(List.of(doc("1"), doc("2")), List.of(doc("3")));

        ArchivalExecutionResult result = service.runArchivalNow();

        assertThat(result.isSkipped()).isFalse();
        assertThat(result.getHotToWarmMoved()).isEqualTo(3);
        assertThat(result.getWarmToColdMoved()).isZero();
        verify(archive, times(3)).save(any(Document.class), eq("C001"));
        verify(hot, times(2)).remove(any(Query.class), eq("C001"));
        verify(cold, never()).storeColdDocument(any(), any());
    }

    @Test
    void failedWarmSavesAreCountedAndKeptInHot() {
        ArchivalProperties.CollectionPolicy p = policy("C001", "createdAt");
        p.setWarmToColdEnabled(false);
        p.setHotRetentionDays(7);
        properties.setCollections(List.of(p));
        when(hot.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(List.of(doc("1"), doc("2")),
                List.of());
        doThrow(new IllegalStateException("archive down")).when(archive).save(any(Document.class), eq("C001"));

        ArchivalExecutionResult result = service.runArchivalNow();

        assertThat(result.getFailed()).isEqualTo(2);
        assertThat(result.getHotToWarmMoved()).isZero();
        verify(hot, never()).remove(any(Query.class), eq("C001"));
    }

    @Test
    void warmRecordsMoveToColdAndStayWarmWhenTheColdWriteFails() {
        ArchivalProperties.CollectionPolicy p = policy("C001", "createdAt");
        p.setHotToWarmEnabled(false);
        p.setWarmRetentionDays(10);
        properties.setCollections(new ArrayList<>(List.of(p)));
        List<Document> batch = List.of(doc("1"), doc("2"));
        when(archive.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(batch, List.of(doc("3")));
        doThrow(new IllegalStateException("s3 down")).when(cold).storeColdDocument("C001", batch.get(1));

        ArchivalExecutionResult result = service.runArchivalNow();

        assertThat(result.getWarmToColdMoved()).isEqualTo(2);
        assertThat(result.getFailed()).isEqualTo(1);
        verify(archive, times(2)).remove(any(Query.class), eq("C001"));
        verify(hot, never()).find(any(Query.class), eq(Document.class), eq("C001"));
    }

    @Test
    void bothTiersRunWhenNothingIsDisabledAndBothFindNothing() {
        properties.setCollections(List.of(policy("C001", "createdAt")));
        when(hot.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(List.of());
        when(archive.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(List.of());

        ArchivalExecutionResult result = service.runArchivalNow();

        assertThat(result.getHotToWarmMoved()).isZero();
        verify(hot).find(any(Query.class), eq(Document.class), eq("C001"));
        verify(archive).find(any(Query.class), eq(Document.class), eq("C001"));
    }

    @Test
    void missingDatabasesAreReportedClearly() {
        @SuppressWarnings("unchecked")
        ObjectProvider<MongoTemplate> none = mock(ObjectProvider.class);
        properties.setCollections(List.of(policy("C001", "createdAt")));
        MongoArchivalService disabledHot = new MongoArchivalService(none, none, properties, cold);
        assertThatThrownBy(disabledHot::runArchivalNow).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("hot database");

        @SuppressWarnings("unchecked")
        ObjectProvider<MongoTemplate> hotOnly = mock(ObjectProvider.class);
        when(hotOnly.getIfAvailable()).thenReturn(hot);
        when(hot.find(any(Query.class), eq(Document.class), eq("C001"))).thenReturn(List.of(doc("1")));
        MongoArchivalService noArchive = new MongoArchivalService(hotOnly, none, properties, cold);
        assertThatThrownBy(noArchive::runArchivalNow).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("archive database");
    }
}
