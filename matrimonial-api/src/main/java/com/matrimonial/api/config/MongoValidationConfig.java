package com.matrimonial.api.config;

import jakarta.validation.Validator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.mongodb.core.mapping.event.ValidatingMongoEventListener;

/**
 * JPA gets automatic pre-persist/pre-update Bean Validation from Hibernate for free once
 * annotations exist on an @Entity. Spring Data MongoDB has no equivalent built-in hook, so this
 * wires the same jakarta.validation annotations (already on every @Document class) into the
 * Mongo save path explicitly.
 */
@Configuration
@Profile("mongo")
public class MongoValidationConfig {

    @Bean
    public ValidatingMongoEventListener validatingMongoEventListener(Validator validator) {
        return new ValidatingMongoEventListener(validator);
    }
}
