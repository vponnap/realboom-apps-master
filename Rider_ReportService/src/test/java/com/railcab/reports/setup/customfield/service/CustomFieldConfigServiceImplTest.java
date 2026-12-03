package com.railcab.reports.setup.customfield.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.exceptions.DuplicateConfigException;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.execution.ReportRedisService;
import com.railcab.reports.constants.EnumHelper.FieldDataType;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.dto.FieldMeta;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigHistoryRepository;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;
import com.railcab.reports.testsupport.TestAuth;

class CustomFieldConfigServiceImplTest {

    private CustomFieldConfigRepository repository;
    private CustomFieldConfigHistoryRepository historyRepository;
    private CustomFieldConfigServiceHelperImpl helper;
    private ArchivalLookupService lookup;
    private ArchivalRetrievalService retrieval;
    private ArchivalCorrectionService correction;
    private ReportRedisService redis;
    private CustomFieldConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(CustomFieldConfigRepository.class);
        historyRepository = mock(CustomFieldConfigHistoryRepository.class);
        helper = mock(CustomFieldConfigServiceHelperImpl.class);
        lookup = mock(ArchivalLookupService.class);
        retrieval = mock(ArchivalRetrievalService.class);
        correction = mock(ArchivalCorrectionService.class);
        redis = mock(ReportRedisService.class);
        service = new CustomFieldConfigServiceImpl(repository, historyRepository, helper, new ObjectMapper(), lookup,
                retrieval, correction);
        ReflectionTestUtils.setField(service, "redisService", redis);
        TestAuth.login("admin-1", "org-a");
        when(repository.save(any(CustomFieldConfig.class))).thenAnswer(i -> {
            CustomFieldConfig c = i.getArgument(0);
            c.setId("cf-1");
            return c;
        });
        when(repository.update(any(CustomFieldConfig.class))).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TestAuth.clear();
    }

    private static CustomFieldConfig config(String product) {
        CustomFieldConfig c = new CustomFieldConfig();
        c.setId("cf-1");
        c.setProductName(product);
        c.setVersion(2);
        c.setIsDeleted(false);
        CustomFieldConfigData data = new CustomFieldConfigData();
        data.setSourceCollection("txns");
        FieldMeta amount = new FieldMeta();
        amount.setFieldName("amount");
        amount.setHeaderName("Amount");
        amount.setDataType(FieldDataType.DECIMAL);
        FieldMeta duplicate = new FieldMeta();
        duplicate.setFieldName("amount");
        duplicate.setHeaderName("Other");
        data.setFields(java.util.Arrays.asList(amount, null, duplicate));
        c.setCustomFieldConfigData(List.of(data));
        return c;
    }

    @Test
    void allConfigsRequireAtLeastOneActiveLatestConfiguration() {
        when(repository.findAllActiveLatest()).thenReturn(null);
        assertThatThrownBy(service::getAllConfigs).isInstanceOf(ResourceNotFoundException.class);
        when(repository.findAllActiveLatest()).thenReturn(List.of());
        assertThatThrownBy(service::getAllConfigs).isInstanceOf(ResourceNotFoundException.class);
        when(repository.findAllActiveLatest()).thenReturn(List.of(config("P")));
        assertThat(service.getAllConfigs()).hasSize(1);
    }

    @Test
    void savingCreatesVersionOneAndRejectsDuplicates() {
        CustomFieldConfig request = config("RIDES");
        when(repository.findByProductName("RIDES")).thenReturn(Optional.empty());

        CustomFieldConfig saved = service.saveCustomConfigs(request);

        assertThat(saved.getVersion()).isEqualTo(1);
        assertThat(saved.getIsLatest()).isTrue();
        assertThat(saved.getActive()).isTrue();
        assertThat(saved.getCreatedBy()).isEqualTo("admin-1");
        verify(redis).create(anyString(), eq(saved), eq("cf-1"));

        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(config("RIDES")));
        assertThatThrownBy(() -> service.saveCustomConfigs(request)).isInstanceOf(DuplicateConfigException.class);

        CustomFieldConfig deleted = config("RIDES");
        deleted.setIsDeleted(true);
        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(deleted));
        doThrow(new IllegalStateException("redis")).when(redis).create(anyString(), any(), anyString());
        assertThat(service.saveCustomConfigs(request)).isNotNull();
    }

    @Test
    void savingTranslatesPersistenceFailures() {
        when(repository.findByProductName(anyString())).thenReturn(Optional.empty());
        doThrow(new DataAccessResourceFailureException("db")).when(repository).save(any());
        assertThatThrownBy(() -> service.saveCustomConfigs(config("P"))).isInstanceOf(DataAccessResourceFailureException.class);

        doThrow(new IllegalStateException("boom")).when(repository).save(any());
        assertThatThrownBy(() -> service.saveCustomConfigs(config("P"))).isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void writesNeedASignedInUser() {
        TestAuth.clear();
        assertThatThrownBy(() -> service.saveCustomConfigs(config("P"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.updateCustomConfig(config("P"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.deleteConfigById("x")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void byIdUsesTheCacheThenTheDatabaseThenTheArchive() {
        CustomFieldConfig cached = config("P");
        when(redis.getById(anyString(), eq("hit"), eq(CustomFieldConfig.class))).thenReturn(cached);
        assertThat(service.getConfigById("hit")).isSameAs(cached);

        when(redis.getById(anyString(), eq("db"), eq(CustomFieldConfig.class))).thenThrow(new IllegalStateException("down"));
        CustomFieldConfig fromDb = config("P");
        when(repository.findByIdActiveLatest("db")).thenReturn(Optional.of(fromDb));
        assertThat(service.getConfigById("db")).isSameAs(fromDb);
        verify(redis).create(anyString(), eq(fromDb), anyString());

        when(repository.findByIdActiveLatest("arch")).thenReturn(Optional.empty());
        CustomFieldConfig archived = config("P");
        when(lookup.findByIdWithFallback(anyString(), eq("arch"), eq(CustomFieldConfig.class))).thenReturn(archived);
        doThrow(new IllegalStateException("down")).when(redis).create(anyString(), eq(archived), anyString());
        assertThat(service.getConfigById("arch")).isSameAs(archived);

        when(repository.findByIdActiveLatest("none")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getConfigById("none")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updatingArchivesTheOldVersionAndBumpsTheVersionInPlace() {
        CustomFieldConfig existing = config("RIDES");
        when(repository.findByProductName("RIDES")).thenReturn(Optional.of(existing));
        when(helper.hasMeaningfulChanges(any(), any())).thenReturn(false);
        CustomFieldConfig request = config("RIDES");
        request.setCustomFieldConfigData(List.of());

        CustomFieldConfig updated = service.updateCustomConfig(request);

        assertThat(updated.getVersion()).isEqualTo(3);
        assertThat(updated.getUpdatedBy()).isEqualTo("admin-1");
        assertThat(updated.getCustomFieldConfigData()).isEmpty();
        verify(historyRepository).save(any());
        verify(redis).update(anyString(), eq(updated), eq("cf-1"));

        doThrow(new IllegalStateException("redis")).when(redis).update(anyString(), any(), anyString());
        assertThat(service.updateCustomConfig(request)).isNotNull();
    }

    @Test
    void updateFailuresAreTranslatedAndMissingConfigurationsMayBeArchived() {
        when(repository.findByProductName("GONE")).thenReturn(Optional.empty());
        CustomFieldConfig noId = config("GONE");
        noId.setId(null);
        assertThatThrownBy(() -> service.updateCustomConfig(noId)).isInstanceOf(ServiceOperationException.class)
                .hasCauseInstanceOf(ResourceNotFoundException.class);

        CustomFieldConfig withId = config("GONE");
        when(retrieval.retrieveById(anyString(), eq("cf-1"))).thenReturn(null);
        assertThatThrownBy(() -> service.updateCustomConfig(withId)).isInstanceOf(ServiceOperationException.class);
        when(retrieval.retrieveById(anyString(), eq("cf-1")))
                .thenReturn(ArchivalRetrieveResponse.builder().tier(ArchivalTier.HOT).build());
        assertThatThrownBy(() -> service.updateCustomConfig(withId)).isInstanceOf(ServiceOperationException.class);

        when(retrieval.retrieveById(anyString(), eq("cf-1")))
                .thenReturn(ArchivalRetrieveResponse.builder().tier(ArchivalTier.COLD).build());
        CustomFieldConfig restored = config("GONE");
        when(lookup.findByIdWithFallback(anyString(), eq("cf-1"), eq(CustomFieldConfig.class))).thenReturn(restored);
        assertThat(service.updateCustomConfig(withId)).isSameAs(restored);
        verify(correction).createCorrection(any(), eq("admin-1"));

        CustomFieldConfig existing = config("DB");
        when(repository.findByProductName("DB")).thenReturn(Optional.of(existing));
        when(helper.hasMeaningfulChanges(any(), any())).thenReturn(false);
        doThrow(new DataAccessResourceFailureException("db")).when(repository).update(any());
        assertThatThrownBy(() -> service.updateCustomConfig(config("DB")))
                .isInstanceOf(DataAccessResourceFailureException.class);
        doThrow(new IllegalStateException("boom")).when(repository).update(any());
        assertThatThrownBy(() -> service.updateCustomConfig(config("DB"))).isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void deletingSoftDeletesTheConfigurationAndEvictsTheCache() {
        CustomFieldConfig existing = config("P");
        when(repository.findById("cf-1")).thenReturn(Optional.of(existing));

        CustomFieldConfig deleted = service.deleteConfigById("cf-1");

        assertThat(deleted.getIsDeleted()).isTrue();
        assertThat(deleted.getActive()).isFalse();
        assertThat(deleted.getIsLatest()).isFalse();
        assertThat(deleted.getDeletedBy()).isEqualTo("admin-1");
        verify(redis).delete(anyString(), eq("cf-1"), eq(CustomFieldConfig.class));

        doThrow(new IllegalStateException("redis")).when(redis).delete(anyString(), anyString(), any());
        existing.setIsDeleted(false);
        assertThat(service.deleteConfigById("cf-1")).isNotNull();
    }

    @Test
    void deletingRejectsMissingOrAlreadyDeletedConfigurationsAndTranslatesFailures() {
        when(repository.findById("none")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteConfigById("none")).isInstanceOf(ResourceNotFoundException.class);

        CustomFieldConfig deleted = config("P");
        deleted.setIsDeleted(true);
        when(repository.findById("gone")).thenReturn(Optional.of(deleted));
        assertThatThrownBy(() -> service.deleteConfigById("gone")).isInstanceOf(ResourceNotFoundException.class);

        when(repository.findById("db")).thenReturn(Optional.of(config("P")));
        doThrow(new DataAccessResourceFailureException("db")).when(repository).update(any());
        assertThatThrownBy(() -> service.deleteConfigById("db")).isInstanceOf(DataAccessResourceFailureException.class);
        when(repository.findById("boom")).thenReturn(Optional.of(config("P")));
        doThrow(new IllegalStateException("boom")).when(repository).update(any());
        assertThatThrownBy(() -> service.deleteConfigById("boom")).isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void lookupsByProductNameTranslateFailures() {
        CustomFieldConfig found = config("P");
        when(repository.findByProductNameActiveLatest("P")).thenReturn(Optional.of(found));
        assertThat(service.getConfigByProductName("P")).isSameAs(found);
        assertThat(service.getConfigIfExistsByProductName(" P ")).isSameAs(found);

        when(repository.findByProductNameActiveLatest("NONE")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getConfigByProductName("NONE")).isInstanceOf(ServiceOperationException.class)
                .hasCauseInstanceOf(ResourceNotFoundException.class);
        assertThat(service.getConfigIfExistsByProductName("NONE")).isNull();

        when(repository.findByProductNameActiveLatest("DB")).thenThrow(new DataAccessResourceFailureException("db"));
        assertThatThrownBy(() -> service.getConfigByProductName("DB")).isInstanceOf(DataAccessResourceFailureException.class);
        assertThatThrownBy(() -> service.getConfigIfExistsByProductName("DB"))
                .isInstanceOf(DataAccessResourceFailureException.class);
        assertThatThrownBy(() -> service.getConfigIfExistsByProductName(null)).isInstanceOf(ServiceOperationException.class);
    }

    @Test
    void fieldsAreReturnedByCollectionWithDuplicateHeadersCollapsed() {
        when(repository.findByProductNameActiveLatest("P")).thenReturn(Optional.of(config("P")));

        Map<String, Object> result = service.getFieldsByProductAndCollection("P", "TXNS");

        assertThat(result).containsEntry("collectionName", "txns");
        @SuppressWarnings("unchecked")
        Map<String, String> fields = (Map<String, String>) result.get("fields");
        assertThat(fields).containsExactly(Map.entry("amount", "Amount"));
    }

    @Test
    void fieldLookupsFailForUnknownProductsCollectionsAndDatabaseErrors() {
        when(repository.findByProductNameActiveLatest("NONE")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getFieldsByProductAndCollection("NONE", "txns"))
                .isInstanceOf(ServiceOperationException.class);

        when(repository.findByProductNameActiveLatest("P")).thenReturn(Optional.of(config("P")));
        assertThatThrownBy(() -> service.getFieldsByProductAndCollection("P", "other"))
                .isInstanceOf(ServiceOperationException.class);

        when(repository.findByProductNameActiveLatest("DB")).thenThrow(new DataAccessResourceFailureException("db"));
        assertThatThrownBy(() -> service.getFieldsByProductAndCollection("DB", "txns"))
                .isInstanceOf(DataAccessResourceFailureException.class);
    }
}
