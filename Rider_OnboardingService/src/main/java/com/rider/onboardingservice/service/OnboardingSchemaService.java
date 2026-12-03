package com.rider.onboardingservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.answers.SubmissionAnswerStore;
import com.rider.onboardingservice.domain.OnboardingSchemaEntity;
import com.rider.onboardingservice.domain.SchemaStatus;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.OnboardingSchemaResponse;
import com.rider.onboardingservice.exception.ConflictException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.repository.OnboardingSchemaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Owns the admin-authored onboarding schema (step/field tree) per type/version, including
 * the Jackson (de)serialization between OnboardingSchemaEntity#definition (a raw JSON
 * String, JSONB-backed — see that entity's javadoc) and the typed OnboardingSchemaDefinition
 * tree that the REST layer accepts/returns directly.
 */
@Service
@RequiredArgsConstructor
public class OnboardingSchemaService {

    private final OnboardingSchemaRepository onboardingSchemaRepository;
    private final ObjectMapper objectMapper;
    private final SubmissionAnswerStore answerStore;

    public List<OnboardingSchemaResponse> listVersions(String typeCode) {
        return onboardingSchemaRepository.findAllByTypeCodeOrderByVersionDesc(typeCode).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public OnboardingSchemaResponse createDraft(String typeCode, OnboardingSchemaDefinition definition) {
        OnboardingSchemaValidator.validate(definition);
        int nextVersion = onboardingSchemaRepository.findAllByTypeCodeOrderByVersionDesc(typeCode).stream()
                .map(OnboardingSchemaEntity::getVersion)
                .max(Integer::compareTo)
                .orElse(0) + 1;

        OnboardingSchemaEntity entity = new OnboardingSchemaEntity();
        entity.setId(UUID.randomUUID().toString());
        entity.setTypeCode(typeCode);
        entity.setVersion(nextVersion);
        entity.setStatus(SchemaStatus.DRAFT);
        entity.setDefinition(writeJson(definition));
        entity.setCreatedAt(Instant.now());
        return toResponse(onboardingSchemaRepository.save(entity));
    }

    @Transactional
    public OnboardingSchemaResponse updateDraft(String typeCode, int version, OnboardingSchemaDefinition definition) {
        OnboardingSchemaEntity entity = getVersionOrThrow(typeCode, version);
        if (entity.getStatus() != SchemaStatus.DRAFT) {
            throw new ConflictException(
                    "Schema " + typeCode + " v" + version + " is " + entity.getStatus() + "; only a DRAFT version can be edited.");
        }
        OnboardingSchemaValidator.validate(definition);
        entity.setDefinition(writeJson(definition));
        return toResponse(onboardingSchemaRepository.save(entity));
    }

    @Transactional
    public OnboardingSchemaResponse publish(String typeCode, int version) {
        OnboardingSchemaEntity entity = getVersionOrThrow(typeCode, version);
        if (entity.getStatus() != SchemaStatus.DRAFT) {
            throw new ConflictException(
                    "Schema " + typeCode + " v" + version + " is " + entity.getStatus() + "; only a DRAFT version can be published.");
        }
        return publishEntity(typeCode, entity);
    }

    /**
     * Rolls back to a previously-published version that was later superseded (and archived) by
     * a newer one -- e.g. the new version turns out to have a mistake and admins want the old
     * form back while they fix it. No submission is affected either way: each one is pinned to
     * whatever version was active when IT was created (see OnboardingSubmissionService#create),
     * never re-read against "whatever's currently published" -- so rolling the published pointer
     * back and forth only changes what NEW submissions from this point on are validated against.
     */
    @Transactional
    public OnboardingSchemaResponse republish(String typeCode, int version) {
        OnboardingSchemaEntity entity = getVersionOrThrow(typeCode, version);
        if (entity.getStatus() != SchemaStatus.ARCHIVED) {
            throw new ConflictException(
                    "Schema " + typeCode + " v" + version + " is " + entity.getStatus() + "; only an ARCHIVED version can be re-published this way.");
        }
        return publishEntity(typeCode, entity);
    }

    private OnboardingSchemaResponse publishEntity(String typeCode, OnboardingSchemaEntity entity) {
        // A draft saved before these checks existed must not go live broken, and neither may a rolled-back version.
        OnboardingSchemaValidator.validate(readJson(entity.getDefinition()));
        onboardingSchemaRepository.findByTypeCodeAndStatus(typeCode, SchemaStatus.PUBLISHED)
                .ifPresent(previouslyPublished -> {
                    previouslyPublished.setStatus(SchemaStatus.ARCHIVED);
                    onboardingSchemaRepository.save(previouslyPublished);
                });

        entity.setStatus(SchemaStatus.PUBLISHED);
        entity.setPublishedAt(Instant.now());
        OnboardingSchemaEntity saved = onboardingSchemaRepository.save(entity);
        // The type's answer table follows the form: created if missing, and given a column for every new field.
        answerStore.syncSchema(typeCode, readJson(saved.getDefinition()));
        return toResponse(saved);
    }

    public OnboardingSchemaEntity getActivePublishedEntity(String typeCode) {
        return onboardingSchemaRepository.findByTypeCodeAndStatus(typeCode, SchemaStatus.PUBLISHED)
                .orElseThrow(() -> new NotFoundException("No PUBLISHED onboarding schema exists for type '" + typeCode + "'."));
    }

    public OnboardingSchemaEntity getVersionOrThrow(String typeCode, int version) {
        return onboardingSchemaRepository.findByTypeCodeAndVersion(typeCode, version)
                .orElseThrow(() -> new NotFoundException(
                        "No schema version " + version + " exists for onboarding type '" + typeCode + "'."));
    }

    public OnboardingSchemaDefinition readDefinition(OnboardingSchemaEntity entity) {
        return readJson(entity.getDefinition());
    }

    private OnboardingSchemaResponse toResponse(OnboardingSchemaEntity entity) {
        return OnboardingSchemaResponse.builder()
                .id(entity.getId())
                .typeCode(entity.getTypeCode())
                .version(entity.getVersion())
                .status(entity.getStatus())
                .definition(readJson(entity.getDefinition()))
                .publishedAt(entity.getPublishedAt())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    private String writeJson(OnboardingSchemaDefinition definition) {
        try {
            return objectMapper.writeValueAsString(definition);
        } catch (JsonProcessingException e) {
            throw new JsonConversionException("Unable to serialize onboarding schema definition.", e);
        }
    }

    private OnboardingSchemaDefinition readJson(String json) {
        try {
            return objectMapper.readValue(json, OnboardingSchemaDefinition.class);
        } catch (JsonProcessingException e) {
            throw new JsonConversionException("Unable to deserialize onboarding schema definition.", e);
        }
    }
}
