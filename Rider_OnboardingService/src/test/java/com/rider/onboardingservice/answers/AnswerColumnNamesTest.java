package com.rider.onboardingservice.answers;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The answer-table naming rule: plain sanitised keys, reserved names, clashes, length limit, legacy naming. */
class AnswerColumnNamesTest {

    @Test
    void keysAreSanitisedToSnakeCaseWithoutAPrefix() {
        assertEquals("full_name", AnswerColumnNames.preferredName("fullName"));
        assertEquals("full_name", AnswerColumnNames.preferredName("full_name"));
        assertEquals("date_of_birth", AnswerColumnNames.preferredName("dateOfBirth"));
        assertEquals("a_b_c_", AnswerColumnNames.preferredName("a-b c!"));
        assertEquals("x1_y", AnswerColumnNames.preferredName("x1Y"));
        assertEquals("abc", AnswerColumnNames.sanitize("ABC"));
    }

    @Test
    void namesAreCutToSixtyThreeCharacters() {
        assertEquals(63, AnswerColumnNames.preferredName("k".repeat(100)).length());
        assertEquals(63, AnswerColumnNames.legacyName("k".repeat(100)).length());
        assertEquals(63, AnswerColumnNames.tableName("x".repeat(100)).length());
    }

    @Test
    void tableNamesAreSanitised() {
        assertEquals("onboarding_answers_demo_type", AnswerColumnNames.tableName("DemoType"));
        assertEquals("onboarding_answers_matrimony_agent_member", AnswerColumnNames.tableName("MATRIMONY_AGENT_MEMBER"));
        assertEquals("onboarding_answers_a_b_c", AnswerColumnNames.tableName("a-b c"));
    }

    @Test
    void keysNamedLikeTheTablesOwnColumnsGetTheFieldPrefix() {
        assertEquals("field_submission_id", AnswerColumnNames.preferredName("submissionId"));
        assertEquals("field_schema_version", AnswerColumnNames.preferredName("schema_version"));
        assertEquals("field_updated_at", AnswerColumnNames.preferredName("updatedAt"));
        Map<String, String> names = AnswerColumnNames.resolve(List.of("updated_at", "name"), Map.of());
        assertEquals(Map.of("updated_at", "field_updated_at", "name", "name"), names);
    }

    @Test
    void keysThatSanitiseToTheSameNameAreSettledInFormOrder() {
        Map<String, String> names = AnswerColumnNames.resolve(List.of("fullName", "full_name", "FullName", "fullName"), Map.of());
        assertEquals(List.of("fullName", "full_name", "FullName"), List.copyOf(names.keySet()));
        assertEquals(List.of("full_name", "full_name_2", "full_name_3"), List.copyOf(names.values()));
    }

    @Test
    void aReservedKeyClashingWithTheSameNameWrittenOutGetsASuffix() {
        Map<String, String> names = AnswerColumnNames.resolve(List.of("field_updated_at", "updatedAt"), Map.of());
        assertEquals("field_updated_at", names.get("field_updated_at"));
        assertEquals("field_updated_at_2", names.get("updatedAt"));
    }

    @Test
    void aSuffixStillFitsWhenTheNameIsAtTheLimit() {
        String a = "a".repeat(70);
        String b = "a".repeat(80);
        Map<String, String> names = AnswerColumnNames.resolve(List.of(a, b), Map.of());
        assertEquals("a".repeat(63), names.get(a));
        assertEquals("a".repeat(61) + "_2", names.get(b));
    }

    @Test
    void aKeyKeepsTheColumnRecordedForItEvenWhenANewKeyComesFirst() {
        // v1 created full_name for fullName; v2 puts a new key full_name first: the old key keeps its column
        Map<String, String> existing = new HashMap<>();
        existing.put("full_name", "fullName");
        existing.put("note", null);   // a column with no recorded key is simply taken
        Map<String, String> names = AnswerColumnNames.resolve(List.of("full_name", "fullName", "note"), existing);
        assertEquals("full_name", names.get("fullName"));
        assertEquals("full_name_2", names.get("full_name"));
        assertEquals("note_2", names.get("note"));
        assertEquals(List.of("full_name", "fullName", "note"), List.copyOf(names.keySet()));
    }

    @Test
    void legacyTablesKeepTheEarlierPrefixAndTheFirstKeyOfASharedName() {
        Map<String, String> names = AnswerColumnNames.resolveLegacy(List.of("fullName", "full_name", "age"));
        assertEquals(Map.of("fullName", "f_full_name", "age", "f_age"), names);
        assertFalse(names.containsKey("full_name"));
    }

    @Test
    void errorsAreDescribedByTypeAndSqlStateNeverByMessage() {
        RuntimeException wrapped = new RuntimeException("Failing row contains (s1, Asha)",
                new SQLException("Failing row contains (s1, Asha)", "23502"));
        String described = AnswerStoreErrors.describe(wrapped);
        assertEquals("RuntimeException (SQL state 23502)", described);
        assertTrue(AnswerStoreErrors.describe(new IllegalStateException("Asha")).equals("IllegalStateException"));
    }
}
