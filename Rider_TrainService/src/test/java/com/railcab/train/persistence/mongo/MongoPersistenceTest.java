package com.railcab.train.persistence.mongo;

import com.railcab.traintest.mongo.MongoPersistenceTestApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Meta-annotation for the MongoDB adapter tests: boots {@link MongoPersistenceTestApplication} against
 * an embedded MongoDB (real server, no Docker). Tests are NOT transactional: clear the collections you
 * touch in a {@code @BeforeEach} (drop them through {@code MongoTemplate}).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@SpringBootTest(classes = MongoPersistenceTestApplication.class, properties = {
        "de.flapdoodle.mongodb.embedded.version=7.0.5"
})
@ActiveProfiles("test-mongo")
public @interface MongoPersistenceTest {
}
