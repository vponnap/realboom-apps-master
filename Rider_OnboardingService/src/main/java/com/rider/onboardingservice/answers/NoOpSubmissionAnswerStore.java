package com.rider.onboardingservice.answers;

import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Selected with {@code onboarding.answers.store=none}: answers live only in {@code onboarding_submissions.answers}. */
@Component
@ConditionalOnProperty(name = "onboarding.answers.store", havingValue = "none")
public class NoOpSubmissionAnswerStore implements SubmissionAnswerStore {

    @Override
    public void syncSchema(String typeCode, OnboardingSchemaDefinition definition) {
        // nothing to do
    }

    @Override
    public void save(String submissionId, String typeCode, int schemaVersion, Map<String, Object> answers,
                     OnboardingSchemaDefinition definition) {
        // nothing to do
    }
}
