package com.rider.onboardingservice.answers;

import com.rider.onboardingservice.domain.SchemaStatus;
import com.rider.onboardingservice.repository.OnboardingSchemaRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import com.rider.onboardingservice.service.OnboardingSchemaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * On every start, makes sure each onboarding type's answer store matches the form that is published now: the table is
 * created if it is missing (copying in the answers already saved for that type) and gets a column for any field it lacks.
 *
 * <p>Without this a form that was published before the answer tables existed, or on another database, would only get its
 * table after someone published a new version or submitted an answer. It is also what recreates, with the plain column
 * naming, the empty answer tables migration V8 dropped: no manual step is needed after that migration. Safe to run every time: it only adds what is missing, and
 * like the rest of the answer store it never stops the service from starting.
 */
@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE)   // a form the seeder publishes on this start is synced by its own publish
@RequiredArgsConstructor
public class AnswerTableSyncRunner implements CommandLineRunner {

    private final OnboardingTypeRepository types;
    private final OnboardingSchemaRepository schemas;
    private final OnboardingSchemaService schemaService;
    private final SubmissionAnswerStore answerStore;

    @Override
    public void run(String... args) {
        try {
            types.findAll().forEach(type -> {
                try {
                    schemas.findByTypeCodeAndStatus(type.getCode(), SchemaStatus.PUBLISHED)
                            .ifPresent(published -> answerStore.syncSchema(type.getCode(), schemaService.readDefinition(published)));
                } catch (RuntimeException e) {
                    log.warn("Could not sync the answer table of {}: {}", type.getCode(), e.getMessage());
                }
            });
        } catch (RuntimeException e) {
            log.warn("Could not sync the answer tables at startup: {}", e.getMessage());
        }
    }
}
