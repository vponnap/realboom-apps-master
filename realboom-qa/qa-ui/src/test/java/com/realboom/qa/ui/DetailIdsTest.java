package com.realboom.qa.ui;

import com.realboom.qa.core.IdSource;
import org.junit.jupiter.api.Test;
import org.opentest4j.TestAbortedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DetailIdsTest {
    private static final String USERS = "GET /api/v1/uam/users?page=0&size=1 | $.responseObject.content[0].id";

    @Test
    void parsesAReadOnlyCallAndItsJsonPath() {
        IdSource source = IdSource.parse(USERS);
        assertThat(source.path()).isEqualTo("/api/v1/uam/users?page=0&size=1");
        assertThat(source.jsonPath()).isEqualTo("$.responseObject.content[0].id");
    }

    @Test
    void refusesAnythingButAGetUnderApi() {
        for (String bad : new String[] {"POST /api/v1/x | $.a", "DELETE /api/v1/x | $.a", "GET http://evil/api/v1/x | $.a", "GET //evil/api/x | $.a",
                "GET /other/x | $.a", "GET /api/../x | $.a", "GET /api/v1/x", "GET /api/v1/x | a.b", "GET /api/v1/x | $", "GET /api/v1/x | $.a;b", null, ""}) {
            assertThatThrownBy(() -> IdSource.parse(bad)).as(String.valueOf(bad)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void readsTheIdOfTheFirstRecord() {
        String body = "{\"responseObject\":{\"content\":[{\"id\":\"3f2b8c1e-1111-4222-8333-444455556666\"},{\"id\":\"second\"}]}}";
        assertThat(IdSource.parse(USERS).extract(body)).contains("3f2b8c1e-1111-4222-8333-444455556666");
    }

    @Test
    void readsNestedKeysNumbersAndRootArrays() {
        assertThat(IdSource.parse("GET /api/v1/c | $.responseObject.content[0].definition.key").extract(
                "{\"responseObject\":{\"content\":[{\"definition\":{\"key\":\"ride.max.radius\"}}]}}")).contains("ride.max.radius");
        assertThat(IdSource.parse("GET /api/v1/p | $[0].profileId").extract("[{\"profileId\":42}]")).contains("42");
        assertThat(IdSource.parse("GET /api/v1/m | $.object.items[0].id").extract("{\"status\":true,\"object\":{\"items\":[{\"id\":\"cr-1\"}]}}")).contains("cr-1");
    }

    @Test
    void anEmptyListGivesNoId() {
        assertThat(IdSource.parse(USERS).extract("{\"responseObject\":{\"content\":[]}}")).isEmpty();
        assertThat(IdSource.parse(USERS).extract("{\"responseObject\":null}")).isEmpty();
        assertThat(IdSource.parse(USERS).extract("{\"responseObject\":{\"content\":[{\"id\":\"  \"}]}}")).isEmpty();
    }

    @Test
    void refusesAnIdThatCouldChangeTheAddressAndNeverQuotesTheAnswer() {
        String body = "{\"responseObject\":{\"content\":[{\"id\":\"../admin?x=1\"}]}}";
        assertThatThrownBy(() -> IdSource.parse(USERS).extract(body)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("admin").hasMessageNotContaining("../");
        assertThatThrownBy(() -> IdSource.parse(USERS).extract("<html>secret page</html>")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("secret");
    }

    @Test
    void putsAPlainIdIntoTheTemplateOnly() {
        assertThat(IdSource.substitute("/admin/finance/transactions/{id}/invoice", "tx-9")).isEqualTo("/admin/finance/transactions/tx-9/invoice");
        assertThatThrownBy(() -> IdSource.substitute("/admin/dashboard", "1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdSource.substitute("/x/{id}", "a/b")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdSource.substitute("/x/{id}", "a".repeat(101))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aFailedListCallFailsAndNamesTheStatusButNotTheAnswer() {
        IdSource source = IdSource.parse(USERS);
        assertThatThrownBy(() -> DetailIds.idFrom(source, 500, "{\"message\":\"db password is hunter2\"}"))
                .isInstanceOf(AssertionError.class).hasMessageContaining("HTTP 500").hasMessageContaining("/api/v1/uam/users").hasMessageNotContaining("hunter2");
        assertThatThrownBy(() -> DetailIds.idFrom(source, 403, "")).hasMessageContaining("HTTP 403");
    }

    @Test
    void noRecordSkipsTheScenarioInsteadOfFailingIt() {
        IdSource source = IdSource.parse(USERS);
        assertThatThrownBy(() -> DetailIds.idFrom(source, 200, "{\"responseObject\":{\"content\":[]}}"))
                .isInstanceOf(TestAbortedException.class).hasMessageContaining("no record");
    }

    @Test
    void aMalformedAnswerFailsWithoutQuotingIt() {
        IdSource source = IdSource.parse(USERS);
        assertThatThrownBy(() -> DetailIds.idFrom(source, 200, "<html>confidential</html>"))
                .isInstanceOf(AssertionError.class).hasMessageNotContaining("confidential");
        assertThat(DetailIds.idFrom(source, 200, "{\"responseObject\":{\"content\":[{\"id\":\"u1\"}]}}")).isEqualTo("u1");
    }
}
