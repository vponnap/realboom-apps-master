package com.rider.onboardingservice.repository.jpa;

import com.rider.onboardingservice.domain.SubmissionStatus;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The approved-subjects query on a real Postgres with the real migrations: only APPROVED submissions of the asked type count,
 * and one organization never learns about another organization's accounts.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=none"})
class ApprovedSubjectsQueryPostgresTest {

    private static EmbeddedPostgres postgres;

    @TestConfiguration
    static class Db {
        @Bean
        DataSource dataSource() throws IOException {
            if (postgres == null) {
                postgres = EmbeddedPostgres.builder().start();
            }
            return postgres.getPostgresDatabase();
        }
    }

    @AfterAll
    static void stop() throws IOException {
        if (postgres != null) {
            postgres.close();
            postgres = null;
        }
    }

    @Autowired
    private JpaOnboardingSubmissionRepository jpa;

    @Autowired
    private JdbcTemplate jdbc;

    private OnboardingSubmissionRepositoryImpl repository;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from onboarding_submissions");
        repository = new OnboardingSubmissionRepositoryImpl(jpa);
        save("DRIVER", "d-a", SubmissionStatus.APPROVED, "org-a");
        save("DRIVER", "d-b", SubmissionStatus.APPROVED, "org-b");
        save("DRIVER", "d-old", SubmissionStatus.APPROVED, null);
        save("DRIVER", "d-review", SubmissionStatus.UNDER_REVIEW, "org-a");
        save("DRIVER", "d-rejected", SubmissionStatus.REJECTED, "org-a");
        save("CUSTOMER", "c-a", SubmissionStatus.APPROVED, "org-a");
    }

    // Rows go in with plain SQL: the answers column is jsonb, which the JPA slice (no app-wide JSON mapper) cannot bind.
    private void save(String type, String subject, SubmissionStatus status, String tenant) {
        jdbc.update("insert into onboarding_submissions (id, type_code, schema_version, subject_id, status, answers, tenant_id,"
                + " created_at, updated_at) values (?, ?, 1, ?, ?, '{}'::jsonb, ?, now(), now())",
                UUID.randomUUID().toString(), type, subject, status.name(), tenant);
    }

    private static final List<String> ASKED = List.of("d-a", "d-b", "d-old", "d-review", "d-rejected", "c-a", "nobody");

    @Test
    void anOrganizationSeesOnlyItsOwnApprovedAccountsAndThoseWithNoOrganization() {
        assertThat(repository.findApprovedSubjectIds("DRIVER", ASKED, false, "org-a")).containsExactlyInAnyOrder("d-a", "d-old");
        assertThat(repository.findApprovedSubjectIds("DRIVER", ASKED, false, "org-b")).containsExactlyInAnyOrder("d-b", "d-old");
    }

    @Test
    void aCallerWithoutAnOrganizationSeesOnlyUnownedOnesAndAnUnrestrictedServiceSeesAll() {
        assertThat(repository.findApprovedSubjectIds("DRIVER", ASKED, false, "")).containsExactly("d-old");
        assertThat(repository.findApprovedSubjectIds("DRIVER", ASKED, true, "")).containsExactlyInAnyOrder("d-a", "d-b", "d-old");
    }

    @Test
    void onlyApprovedSubmissionsOfTheAskedTypeCount() {
        assertThat(repository.findApprovedSubjectIds("CUSTOMER", ASKED, false, "org-a")).containsExactly("c-a");
        assertThat(repository.findApprovedSubjectIds("DRIVER", List.of("d-review", "d-rejected"), false, "org-a")).isEmpty();
        assertThat(repository.findApprovedSubjectIds("DRIVER", List.of(), false, "org-a")).isEmpty();
    }
}
