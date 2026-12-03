package com.railcab.train.persistence;

import com.railcab.traintest.PersistenceTestApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Meta-annotation for the repository tests: boots {@link PersistenceTestApplication} against the
 * in-memory H2 database from {@code application-test.properties} and rolls every test back.
 * (The {@code @DataJpaTest} slice module is not on this project's test classpath.)
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@SpringBootTest(classes = PersistenceTestApplication.class)
@ActiveProfiles("test")
@Transactional
public @interface PersistenceTest {
}
