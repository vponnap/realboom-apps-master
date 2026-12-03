package com.rider.onboardingservice.service;

import com.rider.onboardingservice.domain.OnboardingTypeEntity;
import com.rider.onboardingservice.dto.OnboardingTypeRequest;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OnboardingTypeService {

    private final OnboardingTypeRepository onboardingTypeRepository;

    public List<OnboardingTypeEntity> listAll() {
        return onboardingTypeRepository.findAll();
    }

    public OnboardingTypeEntity create(OnboardingTypeRequest request) {
        String code = request.getCode().trim().toUpperCase();
        if (onboardingTypeRepository.existsByCode(code)) {
            throw new ConflictException("An onboarding type with code '" + code + "' already exists.");
        }
        OnboardingTypeEntity entity = new OnboardingTypeEntity();
        entity.setId(UUID.randomUUID().toString());
        entity.setCode(code);
        entity.setDisplayName(request.getDisplayName());
        entity.setActive(true);
        entity.setRequiresReview(request.isRequiresReview());
        entity.setWorkflowProcessKey(cleanKey(request.getWorkflowProcessKey()));
        return onboardingTypeRepository.save(entity);
    }

    /** Points a type at a different review process; blank resets it to the default (generic-review). */
    public OnboardingTypeEntity setWorkflowProcessKey(String code, String processKey) {
        OnboardingTypeEntity entity = onboardingTypeRepository.findByCode(code.trim().toUpperCase())
                .orElseThrow(() -> new NotFoundException("No onboarding type found with code '" + code + "'."));
        entity.setWorkflowProcessKey(cleanKey(processKey));
        return onboardingTypeRepository.save(entity);
    }

    /** Sets the process only when the type has none yet, so an admin's later choice is never overwritten. */
    public void setWorkflowProcessKeyIfAbsent(String code, String processKey) {
        onboardingTypeRepository.findByCode(code.trim().toUpperCase()).ifPresent(entity -> {
            if (entity.getWorkflowProcessKey() == null || entity.getWorkflowProcessKey().isBlank()) {
                entity.setWorkflowProcessKey(cleanKey(processKey));
                onboardingTypeRepository.save(entity);
            }
        });
    }

    private static String cleanKey(String key) {
        return key == null || key.isBlank() ? null : key.trim();
    }

    public OnboardingTypeEntity setRequiresReview(String code, boolean requiresReview) {
        OnboardingTypeEntity entity = onboardingTypeRepository.findByCode(code.trim().toUpperCase())
                .orElseThrow(() -> new NotFoundException("No onboarding type found with code '" + code + "'."));
        entity.setRequiresReview(requiresReview);
        return onboardingTypeRepository.save(entity);
    }
}
