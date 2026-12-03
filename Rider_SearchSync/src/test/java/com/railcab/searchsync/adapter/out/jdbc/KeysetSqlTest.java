package com.railcab.searchsync.adapter.out.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.IndexCheck;
import com.railcab.searchsync.domain.job.SourceSpec;
import com.railcab.searchsync.domain.source.ReadRequest;
import com.railcab.searchsync.domain.source.SourceCursor;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The keyset SQL: seek predicates instead of OFFSET, bound parameters only, hostile names refused. */
class KeysetSqlTest {

    private static SourceSpec table(String entity, String key, String tenant, String updated, String where, List<String> columns) {
        return new SourceSpec("jdbc", "c", entity, null, columns, where, key, tenant, updated, IndexCheck.ENFORCE, null, null);
    }

    private static SourceSpec query(String sql) {
        return new SourceSpec("jdbc", "c", null, sql, List.of(), null, "id", "tenant_id", "updated_at", IndexCheck.ENFORCE, null, null);
    }

    @Test
    void firstPageOrdersByKeyWithoutOffset() {
        KeysetSql.Statement s = KeysetSql.page(table("uam_users", "id", "tenant_id", "updated_at", null, List.of()), ReadRequest.all(100), null);
        assertThat(s.sql()).isEqualTo("SELECT * FROM uam_users ORDER BY id");
        assertThat(s.parameters()).isEmpty();
        assertThat(s.sql().toUpperCase()).doesNotContain("OFFSET").doesNotContain("LIMIT");
    }

    @Test
    void nextPageSeeksAfterTheLastKeyWithABoundParameter() {
        KeysetSql.Statement s = KeysetSql.page(table("uam_users", "id", null, null, null, List.of()), ReadRequest.all(100),
                new SourceCursor(null, "u-42"));
        assertThat(s.sql()).isEqualTo("SELECT * FROM uam_users WHERE id > ? ORDER BY id");
        assertThat(s.parameters()).containsExactly("u-42");
    }

    @Test
    void updatedAtReadsUseATupleKeysetAndBoundRangeValues() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-02-01T00:00:00Z");
        Instant last = Instant.parse("2026-01-05T00:00:00Z");
        ReadRequest request = new ReadRequest(from, to, true, "org-1", null, 50);
        KeysetSql.Statement s = KeysetSql.page(table("t", "id", "tenant_id", "updated_at", null, List.of()), request,
                new SourceCursor(last, 7L));
        assertThat(s.sql()).isEqualTo("SELECT * FROM t WHERE tenant_id = ? AND updated_at >= ? AND updated_at < ? "
                + "AND (updated_at > ? OR (updated_at = ? AND id > ?)) ORDER BY updated_at, id");
        assertThat(s.parameters()).containsExactly("org-1", from, to, last, last, 7L);
    }

    @Test
    void anUpdatedAtReadWithoutBoundsSkipsRowsWithoutAnUpdatedAt() {
        KeysetSql.Statement s = KeysetSql.page(table("t", "id", null, "updated_at", null, List.of()),
                new ReadRequest(null, null, true, null, null, 10), null);
        assertThat(s.sql()).contains("updated_at IS NOT NULL").endsWith("ORDER BY updated_at, id");
    }

    @Test
    void aCustomQueryIsWrappedInASubqueryAndColumnsAreExplicit() {
        KeysetSql.Statement s = KeysetSql.page(query("SELECT u.id AS id, u.tenant_id FROM uam_users u"), ReadRequest.all(10), null);
        assertThat(s.sql()).isEqualTo("SELECT * FROM (SELECT u.id AS id, u.tenant_id FROM uam_users u) q ORDER BY id");
        KeysetSql.Statement cols = KeysetSql.page(table("t", "id", "tenant_id", "updated_at", null, List.of("name")), ReadRequest.all(10), null);
        assertThat(cols.sql()).startsWith("SELECT name, id, tenant_id, updated_at FROM t");
    }

    @Test
    void theStaticWhereIsKeptAsOneParenthesisedFragment() {
        KeysetSql.Statement s = KeysetSql.page(table("t", "id", null, null, "deleted = false", List.of()), ReadRequest.all(10), null);
        assertThat(s.sql()).isEqualTo("SELECT * FROM t WHERE (deleted = false) ORDER BY id");
    }

    @Test
    void hostileNamesAreRefusedNotEscaped() {
        for (String bad : new String[] {"t; DROP TABLE x", "t--", "t u", "\"t\"", "t) UNION SELECT 1 --", "1t"}) {
            assertThatThrownBy(() -> KeysetSql.page(table(bad, "id", null, null, null, List.of()), ReadRequest.all(1), null))
                    .as(bad).isInstanceOf(InvalidJobException.class);
        }
        assertThatThrownBy(() -> KeysetSql.page(table("t", "id; DROP", null, null, null, List.of()), ReadRequest.all(1), null))
                .isInstanceOf(InvalidJobException.class);
        assertThatThrownBy(() -> KeysetSql.page(table("t", "id", null, null, null, List.of("a, (select 1)")), ReadRequest.all(1), null))
                .isInstanceOf(InvalidJobException.class);
    }

    @Test
    void hostileFragmentsAndQueriesAreRefused() {
        for (String bad : new String[] {"1=1; DELETE FROM t", "a = 1 -- x", "a = 1 /* x */", "x IN (SELECT 1) OR 1=1 UNION SELECT 2; drop table t"}) {
            assertThatThrownBy(() -> KeysetSql.page(table("t", "id", null, null, bad, List.of()), ReadRequest.all(1), null))
                    .as(bad).isInstanceOf(InvalidJobException.class);
        }
        assertThatThrownBy(() -> KeysetSql.page(query("DELETE FROM t"), ReadRequest.all(1), null)).isInstanceOf(InvalidJobException.class);
        assertThatThrownBy(() -> KeysetSql.page(query("SELECT 1; SELECT 2"), ReadRequest.all(1), null)).isInstanceOf(InvalidJobException.class);
        assertThatThrownBy(() -> KeysetSql.page(query("SELECT * INTO backup FROM t"), ReadRequest.all(1), null))
                .isInstanceOf(InvalidJobException.class);
    }

    @Test
    void tenantAndKeysValuesAreNeverConcatenated() {
        String hostile = "x' OR '1'='1";
        KeysetSql.Statement page = KeysetSql.page(table("t", "id", "tenant_id", null, null, List.of()),
                new ReadRequest(null, null, false, hostile, null, 10), new SourceCursor(null, hostile));
        assertThat(page.sql()).doesNotContain("OR '1'").contains("tenant_id = ?").contains("id > ?");
        assertThat(page.parameters()).containsExactly(hostile, hostile);
        KeysetSql.Statement lookup = KeysetSql.lookup(table("t", "id", null, null, null, List.of()), List.of(hostile, "b"));
        assertThat(lookup.sql()).isEqualTo("SELECT id FROM t WHERE id IN (?,?)");
        assertThat(lookup.parameters()).containsExactly(hostile, "b");
    }
}
