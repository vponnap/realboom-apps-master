package com.rider.onboardingservice.repository.jpa;

import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.domain.SchemaStatus;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The adapters hand each port call to Spring Data unchanged, except that a missing organization is searched as "none". */
class RepositoryAdaptersTest {

    @Test
    void submissionAdapterDelegatesAndTurnsANullOrganizationIntoNone() {
        JpaOnboardingSubmissionRepository jpa = mock(JpaOnboardingSubmissionRepository.class);
        OnboardingSubmissionRepositoryImpl adapter = new OnboardingSubmissionRepositoryImpl(jpa);
        OnboardingSubmissionEntity entity = new OnboardingSubmissionEntity();
        Pageable pageable = PageRequest.of(0, 5);
        Page<OnboardingSubmissionEntity> page = new PageImpl<>(List.of(entity));
        when(jpa.save(entity)).thenReturn(entity);
        when(jpa.findById("s1")).thenReturn(Optional.of(entity));
        when(jpa.nextReferenceNumber()).thenReturn(41L);
        when(jpa.search("T", "S", "q", false, "", pageable)).thenReturn(page);
        when(jpa.search("T", "S", "q", false, "org", pageable)).thenReturn(new PageImpl<>(List.of()));

        assertSame(entity, adapter.save(entity));
        assertSame(entity, adapter.findById("s1").orElseThrow());
        assertEquals(41L, adapter.nextReferenceNumber());
        assertSame(page, adapter.search("T", "S", "q", false, null, pageable));
        assertTrue(adapter.search("T", "S", "q", false, "org", pageable).isEmpty());
    }

    @Test
    void subjectLookupUsesTheNoOrganizationQueryOnlyForANullOrganization() {
        JpaOnboardingSubmissionRepository jpa = mock(JpaOnboardingSubmissionRepository.class);
        OnboardingSubmissionRepositoryImpl adapter = new OnboardingSubmissionRepositoryImpl(jpa);
        OnboardingSubmissionEntity none = new OnboardingSubmissionEntity();
        OnboardingSubmissionEntity orgA = new OnboardingSubmissionEntity();
        when(jpa.findFirstByTypeCodeAndSubjectIdAndTenantIdIsNullOrderByCreatedAtAsc("T", "u1")).thenReturn(Optional.of(none));
        when(jpa.findFirstByTypeCodeAndSubjectIdAndTenantIdOrderByCreatedAtAsc("T", "u1", "org-a")).thenReturn(Optional.of(orgA));
        when(jpa.findFirstByTypeCodeAndSubjectIdAndTenantIdOrderByCreatedAtAsc("T", "u1", "org-b")).thenReturn(Optional.empty());

        assertSame(none, adapter.findByTypeCodeAndSubjectIdAndTenantId("T", "u1", null).orElseThrow());
        assertSame(orgA, adapter.findByTypeCodeAndSubjectIdAndTenantId("T", "u1", "org-a").orElseThrow());
        assertFalse(adapter.findByTypeCodeAndSubjectIdAndTenantId("T", "u1", "org-b").isPresent());
    }

    @Test
    void approvedSubjectLookupAsksForApprovedOnesTurnsANullOrganizationIntoNoneAndSkipsNoIds() {
        JpaOnboardingSubmissionRepository jpa = mock(JpaOnboardingSubmissionRepository.class);
        OnboardingSubmissionRepositoryImpl adapter = new OnboardingSubmissionRepositoryImpl(jpa);
        when(jpa.findSubjectIdsWithStatus("DRIVER", List.of("d1"), SubmissionStatus.APPROVED, false, "")).thenReturn(List.of("d1"));
        when(jpa.findSubjectIdsWithStatus("DRIVER", List.of("d1"), SubmissionStatus.APPROVED, false, "org-a")).thenReturn(List.of());

        assertEquals(List.of("d1"), adapter.findApprovedSubjectIds("DRIVER", List.of("d1"), false, null));
        assertTrue(adapter.findApprovedSubjectIds("DRIVER", List.of("d1"), false, "org-a").isEmpty());
        assertTrue(adapter.findApprovedSubjectIds("DRIVER", List.of(), false, "org-a").isEmpty());
        assertTrue(adapter.findApprovedSubjectIds("DRIVER", null, false, "org-a").isEmpty());
    }

    @Test
    void typeAdapterDelegates() {
        JpaOnboardingTypeRepository jpa = mock(JpaOnboardingTypeRepository.class);
        OnboardingTypeRepositoryImpl adapter = new OnboardingTypeRepositoryImpl(jpa);
        OnboardingTypeEntity type = new OnboardingTypeEntity();
        when(jpa.save(type)).thenReturn(type);
        when(jpa.findByCode("DRIVER")).thenReturn(Optional.of(type));
        when(jpa.findAll()).thenReturn(List.of(type));
        when(jpa.existsByCode("DRIVER")).thenReturn(true);

        assertSame(type, adapter.save(type));
        assertSame(type, adapter.findByCode("DRIVER").orElseThrow());
        assertEquals(1, adapter.findAll().size());
        assertTrue(adapter.existsByCode("DRIVER"));
        assertFalse(adapter.existsByCode("OTHER"));
    }

    @Test
    void schemaAdapterDelegates() {
        JpaOnboardingSchemaRepository jpa = mock(JpaOnboardingSchemaRepository.class);
        OnboardingSchemaRepositoryImpl adapter = new OnboardingSchemaRepositoryImpl(jpa);
        OnboardingSchemaEntity schema = new OnboardingSchemaEntity();
        when(jpa.save(schema)).thenReturn(schema);
        when(jpa.findByTypeCodeAndVersion("D", 2)).thenReturn(Optional.of(schema));
        when(jpa.findByTypeCodeAndStatus("D", SchemaStatus.PUBLISHED)).thenReturn(Optional.of(schema));
        when(jpa.findAllByTypeCodeOrderByVersionDesc("D")).thenReturn(List.of(schema));

        assertSame(schema, adapter.save(schema));
        assertSame(schema, adapter.findByTypeCodeAndVersion("D", 2).orElseThrow());
        assertSame(schema, adapter.findByTypeCodeAndStatus("D", SchemaStatus.PUBLISHED).orElseThrow());
        assertEquals(1, adapter.findAllByTypeCodeOrderByVersionDesc("D").size());
        verify(jpa).save(schema);
    }
}
