package com.rider.onboardingservice.readiness.config;

import com.rider.onboardingservice.readiness.application.OnboardingReadinessService;
import com.rider.onboardingservice.readiness.application.ReviewProcessLookup;
import com.rider.onboardingservice.repository.OnboardingSchemaRepository;
import com.rider.onboardingservice.repository.OnboardingTypeRepository;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Wiring of the readiness feature: binds {@link ReadinessProperties} and builds the evaluator. No logic. */
@Configuration
@EnableConfigurationProperties(ReadinessProperties.class)
public class ReadinessConfig {

    @Bean
    public OnboardingReadinessService onboardingReadinessService(OnboardingTypeRepository types,
                                                                 OnboardingSchemaRepository schemas,
                                                                 ReviewProcessLookup processLookup,
                                                                 Clock clock, ReadinessProperties properties) {
        return new OnboardingReadinessService(types, schemas, processLookup, clock, properties.timeBudget());
    }
}
