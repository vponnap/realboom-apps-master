package com.rider.onboardingservice.answers;

import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.domain.SchemaStatus;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.repository.OnboardingSchemaRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.service.OnboardingSchemaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnswerTableSyncRunnerTest {

    private OnboardingTypeRepository types;
    private OnboardingSchemaRepository schemas;
    private OnboardingSchemaService schemaService;
    private SubmissionAnswerStore store;
    private AnswerTableSyncRunner runner;

    @BeforeEach
    void setUp() {
        types = mock(OnboardingTypeRepository.class);
        schemas = mock(OnboardingSchemaRepository.class);
        schemaService = mock(OnboardingSchemaService.class);
        store = mock(SubmissionAnswerStore.class);
        runner = new AnswerTableSyncRunner(types, schemas, schemaService, store);
    }

    private static OnboardingTypeEntity type(String code) {
        OnboardingTypeEntity t = new OnboardingTypeEntity();
        t.setCode(code);
        return t;
    }

    @Test
    void everyTypeWithAPublishedFormGetsItsAnswerTableSynced() {
        OnboardingSchemaEntity published = new OnboardingSchemaEntity();
        OnboardingSchemaDefinition definition = new OnboardingSchemaDefinition();
        when(types.findAll()).thenReturn(List.of(type("MATRIMONY_MEMBER"), type("NO_FORM_YET")));
        when(schemas.findByTypeCodeAndStatus("MATRIMONY_MEMBER", SchemaStatus.PUBLISHED)).thenReturn(Optional.of(published));
        when(schemas.findByTypeCodeAndStatus("NO_FORM_YET", SchemaStatus.PUBLISHED)).thenReturn(Optional.empty());
        when(schemaService.readDefinition(published)).thenReturn(definition);

        runner.run();

        verify(store).syncSchema("MATRIMONY_MEMBER", definition);
        verify(store, never()).syncSchema(eq("NO_FORM_YET"), any());
    }

    @Test
    void oneTypeFailingDoesNotStopTheOthersOrTheStartup() {
        OnboardingSchemaEntity published = new OnboardingSchemaEntity();
        OnboardingSchemaDefinition definition = new OnboardingSchemaDefinition();
        when(types.findAll()).thenReturn(List.of(type("BROKEN"), type("DRIVER")));
        when(schemas.findByTypeCodeAndStatus("BROKEN", SchemaStatus.PUBLISHED)).thenThrow(new IllegalStateException("boom"));
        when(schemas.findByTypeCodeAndStatus("DRIVER", SchemaStatus.PUBLISHED)).thenReturn(Optional.of(published));
        when(schemaService.readDefinition(published)).thenReturn(definition);

        assertDoesNotThrow(() -> runner.run());

        verify(store).syncSchema("DRIVER", definition);
    }

    @Test
    void aFailureListingTypesDoesNotStopTheStartup() {
        when(types.findAll()).thenThrow(new IllegalStateException("db down"));

        assertDoesNotThrow(() -> runner.run());
        verify(store, never()).syncSchema(any(), any());
    }
}
