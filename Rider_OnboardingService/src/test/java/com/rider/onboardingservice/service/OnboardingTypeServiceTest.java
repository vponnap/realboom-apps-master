package com.rider.onboardingservice.service;

import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.dto.OnboardingTypeRequest;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Which workflow process reviews an onboarding type: seeded default, never overriding an admin's choice. */
class OnboardingTypeServiceTest {

    private OnboardingTypeRepository repository;
    private OnboardingTypeService service;

    @BeforeEach
    void setUp() {
        repository = mock(OnboardingTypeRepository.class);
        service = new OnboardingTypeService(repository);
        when(repository.save(any(OnboardingTypeEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private OnboardingTypeEntity existing(String key) {
        OnboardingTypeEntity entity = new OnboardingTypeEntity();
        entity.setCode("DRIVER");
        entity.setWorkflowProcessKey(key);
        when(repository.findByCode("DRIVER")).thenReturn(Optional.of(entity));
        return entity;
    }

    @Test
    void aNewTypeStoresTheProcessItWasCreatedWith() {
        OnboardingTypeRequest request = new OnboardingTypeRequest();
        request.setCode("driver");
        request.setDisplayName("Driver");
        request.setWorkflowProcessKey("  onboarding-two-step-review ");

        OnboardingTypeEntity created = service.create(request);

        assertEquals("onboarding-two-step-review", created.getWorkflowProcessKey());
    }

    @Test
    void aBlankProcessKeyMeansTheDefault() {
        OnboardingTypeRequest request = new OnboardingTypeRequest();
        request.setCode("customer");
        request.setDisplayName("Customer");
        request.setWorkflowProcessKey("   ");

        assertNull(service.create(request).getWorkflowProcessKey());
    }

    @Test
    void theSeedDefaultIsAppliedToATypeThatHasNone() {
        OnboardingTypeEntity entity = existing(null);

        service.setWorkflowProcessKeyIfAbsent("DRIVER", "onboarding-two-step-review");

        assertEquals("onboarding-two-step-review", entity.getWorkflowProcessKey());
    }

    @Test
    void theSeedDefaultNeverOverwritesAnAdminsChoice() {
        OnboardingTypeEntity entity = existing("my-custom-review");

        service.setWorkflowProcessKeyIfAbsent("DRIVER", "onboarding-two-step-review");

        assertEquals("my-custom-review", entity.getWorkflowProcessKey());
        verify(repository, never()).save(any());
    }

    @Test
    void anAdminCanChangeAndResetTheProcess() {
        OnboardingTypeEntity entity = existing("generic-review");

        service.setWorkflowProcessKey("driver", "onboarding-two-step-review");
        assertEquals("onboarding-two-step-review", entity.getWorkflowProcessKey());

        service.setWorkflowProcessKey("driver", "");
        assertNull(entity.getWorkflowProcessKey());
    }
}
