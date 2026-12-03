package com.rider.onboardingservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.answers.SubmissionAnswerStore;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.SchemaStatus;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.OnboardingSchemaResponse;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.repository.OnboardingSchemaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OnboardingSchemaServiceTest {

    private OnboardingSchemaRepository repository;
    private SubmissionAnswerStore answerStore;
    private OnboardingSchemaService service;

    @BeforeEach
    void setUp() {
        repository = mock(OnboardingSchemaRepository.class);
        answerStore = mock(SubmissionAnswerStore.class);
        service = new OnboardingSchemaService(repository, new ObjectMapper(), answerStore);
        when(repository.save(any(OnboardingSchemaEntity.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static OnboardingSchemaEntity schema(int version, SchemaStatus status) {
        OnboardingSchemaEntity e = new OnboardingSchemaEntity();
        e.setId("id-" + version);
        e.setTypeCode("DRIVER");
        e.setVersion(version);
        e.setStatus(status);
        e.setDefinition("{\"steps\":[{\"key\":\"s\",\"title\":\"S\",\"fields\":[]}]}");
        return e;
    }

    private static OnboardingSchemaDefinition definition() {
        OnboardingSchemaDefinition d = new OnboardingSchemaDefinition();
        SchemaStep step = new SchemaStep();
        step.setKey("k");
        d.getSteps().add(step);
        return d;
    }

    @Test
    void listVersionsMapsEveryVersion() {
        when(repository.findAllByTypeCodeOrderByVersionDesc("DRIVER"))
                .thenReturn(List.of(schema(2, SchemaStatus.PUBLISHED), schema(1, SchemaStatus.ARCHIVED)));

        List<OnboardingSchemaResponse> list = service.listVersions("DRIVER");

        assertEquals(2, list.size());
        assertEquals(SchemaStatus.ARCHIVED, list.get(1).getStatus());
        assertEquals("S", list.get(0).getDefinition().getSteps().get(0).getTitle());
    }

    @Test
    void aNewDraftGetsTheNextVersionNumber() {
        when(repository.findAllByTypeCodeOrderByVersionDesc("DRIVER"))
                .thenReturn(List.of(schema(2, SchemaStatus.PUBLISHED), schema(1, SchemaStatus.ARCHIVED)));
        assertEquals(3, service.createDraft("DRIVER", definition()).getVersion());

        when(repository.findAllByTypeCodeOrderByVersionDesc("NEW")).thenReturn(List.of());
        OnboardingSchemaResponse first = service.createDraft("NEW", definition());
        assertEquals(1, first.getVersion());
        assertEquals(SchemaStatus.DRAFT, first.getStatus());
        assertNotNull(first.getId());
    }

    @Test
    void onlyADraftCanBeEditedOrPublished() {
        OnboardingSchemaEntity published = schema(1, SchemaStatus.PUBLISHED);
        when(repository.findByTypeCodeAndVersion("DRIVER", 1)).thenReturn(Optional.of(published));

        assertThrows(ConflictException.class, () -> service.updateDraft("DRIVER", 1, definition()));
        assertThrows(ConflictException.class, () -> service.publish("DRIVER", 1));
        assertThrows(ConflictException.class, () -> service.republish("DRIVER", 1));
        verify(repository, never()).save(any());
    }

    @Test
    void updatingADraftReplacesItsDefinition() {
        OnboardingSchemaEntity draft = schema(1, SchemaStatus.DRAFT);
        when(repository.findByTypeCodeAndVersion("DRIVER", 1)).thenReturn(Optional.of(draft));

        OnboardingSchemaResponse r = service.updateDraft("DRIVER", 1, definition());

        assertEquals("k", r.getDefinition().getSteps().get(0).getKey());
    }

    @Test
    void publishingArchivesThePreviousVersionAndSyncsTheAnswerTable() {
        OnboardingSchemaEntity previous = schema(1, SchemaStatus.PUBLISHED);
        OnboardingSchemaEntity draft = schema(2, SchemaStatus.DRAFT);
        when(repository.findByTypeCodeAndVersion("DRIVER", 2)).thenReturn(Optional.of(draft));
        when(repository.findByTypeCodeAndStatus("DRIVER", SchemaStatus.PUBLISHED)).thenReturn(Optional.of(previous));

        OnboardingSchemaResponse r = service.publish("DRIVER", 2);

        assertEquals(SchemaStatus.PUBLISHED, r.getStatus());
        assertEquals(SchemaStatus.ARCHIVED, previous.getStatus());
        assertNotNull(draft.getPublishedAt());
        verify(answerStore).syncSchema(any(), any());
    }

    @Test
    void republishRestoresAnArchivedVersion() {
        OnboardingSchemaEntity archived = schema(1, SchemaStatus.ARCHIVED);
        when(repository.findByTypeCodeAndVersion("DRIVER", 1)).thenReturn(Optional.of(archived));
        when(repository.findByTypeCodeAndStatus("DRIVER", SchemaStatus.PUBLISHED)).thenReturn(Optional.empty());

        assertEquals(SchemaStatus.PUBLISHED, service.republish("DRIVER", 1).getStatus());
    }

    /** The form the QA run stored in prod: a pattern that does not compile and a minimum length above the maximum. */
    private static OnboardingSchemaDefinition brokenDefinition() {
        OnboardingSchemaDefinition d = new OnboardingSchemaDefinition();
        SchemaStep step = new SchemaStep();
        step.setKey("s");
        com.rider.onboardingservice.dto.SchemaField f = new com.rider.onboardingservice.dto.SchemaField();
        f.setKey("name");
        f.setPattern("[");
        f.setMinLength(10);
        f.setMaxLength(2);
        step.getFields().add(f);
        d.getSteps().add(step);
        return d;
    }

    @Test
    void aBrokenFormIsRefusedOnSaveAndNothingIsWritten() {
        String message = assertThrows(com.rider.onboardingservice.exception.OnboardingException.class,
                () -> service.createDraft("DRIVER", brokenDefinition())).getMessage();
        org.junit.jupiter.api.Assertions.assertTrue(message.contains("regular expression") && message.contains("minimum length (10)"));

        OnboardingSchemaEntity draft = schema(1, SchemaStatus.DRAFT);
        when(repository.findByTypeCodeAndVersion("DRIVER", 1)).thenReturn(Optional.of(draft));
        assertThrows(com.rider.onboardingservice.exception.OnboardingException.class,
                () -> service.updateDraft("DRIVER", 1, brokenDefinition()));
        verify(repository, never()).save(any());
    }

    @Test
    void aBrokenDraftAlreadyStoredCannotBePublishedOrRolledBack() throws Exception {
        String broken = new ObjectMapper().writeValueAsString(brokenDefinition());
        OnboardingSchemaEntity draft = schema(2, SchemaStatus.DRAFT);
        draft.setDefinition(broken);
        OnboardingSchemaEntity archived = schema(1, SchemaStatus.ARCHIVED);
        archived.setDefinition(broken);
        when(repository.findByTypeCodeAndVersion("DRIVER", 2)).thenReturn(Optional.of(draft));
        when(repository.findByTypeCodeAndVersion("DRIVER", 1)).thenReturn(Optional.of(archived));

        assertThrows(com.rider.onboardingservice.exception.OnboardingException.class, () -> service.publish("DRIVER", 2));
        assertThrows(com.rider.onboardingservice.exception.OnboardingException.class, () -> service.republish("DRIVER", 1));
        assertEquals(SchemaStatus.DRAFT, draft.getStatus());
        verify(repository, never()).save(any());
        verify(answerStore, never()).syncSchema(any(), any());
    }

    @Test
    void missingSchemasAreNotFound() {
        when(repository.findByTypeCodeAndStatus("X", SchemaStatus.PUBLISHED)).thenReturn(Optional.empty());
        when(repository.findByTypeCodeAndVersion("X", 9)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.getActivePublishedEntity("X"));
        assertThrows(NotFoundException.class, () -> service.getVersionOrThrow("X", 9));
    }

    @Test
    void corruptStoredDefinitionsAreReportedNotSwallowed() {
        OnboardingSchemaEntity broken = schema(1, SchemaStatus.DRAFT);
        broken.setDefinition("{not json");
        assertThrows(JsonConversionException.class, () -> service.readDefinition(broken));
    }
}
