package com.railcab.searchsync.adapter.in.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.SyncMode;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

/** Launch arguments: strict, with clear errors (exit code 2). */
class ArgumentParserTest {

    private static LaunchRequest parse(String... args) {
        return ArgumentParser.parse(new DefaultApplicationArguments(args));
    }

    @Test
    void aJobAloneMeansFullAndNoFlags() {
        LaunchRequest r = parse("--job=uam-user-mongo");
        assertThat(r.jobs()).containsExactly("uam-user-mongo");
        assertThat(r.options().mode()).isEqualTo(SyncMode.FULL);
        assertThat(r.options().dryRun()).isFalse();
        assertThat(r.options().confirm()).isFalse();
        assertThat(r.options().runKey()).isNull();
    }

    @Test
    void severalJobsAndAllOptionsAreParsed() {
        LaunchRequest r = parse("--job=a,b", "--mode=date_range", "--from=2026-01-01", "--to=2026-01-31T00:00:00Z", "--dry-run",
                "--tenant=org-1", "--confirm=true", "--run-key=nightly-1");
        assertThat(r.jobs()).containsExactly("a", "b");
        assertThat(r.options().mode()).isEqualTo(SyncMode.DATE_RANGE);
        assertThat(r.options().from()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
        assertThat(r.options().to()).isEqualTo(Instant.parse("2026-01-31T00:00:00Z"));
        assertThat(r.options().dryRun()).isTrue();
        assertThat(r.options().confirm()).isTrue();
        assertThat(r.options().tenant()).isEqualTo("org-1");
        assertThat(r.options().runKey()).isEqualTo("nightly-1");
    }

    @Test
    void badInputIsRejected() {
        assertThatThrownBy(() -> parse()).isInstanceOf(InvalidJobException.class).hasMessageContaining("--job");
        assertThatThrownBy(() -> parse("--job=a", "--mode=nope")).isInstanceOf(InvalidJobException.class).hasMessageContaining("--mode");
        assertThatThrownBy(() -> parse("--job=a", "--from=yesterday")).isInstanceOf(InvalidJobException.class).hasMessageContaining("--from");
        assertThatThrownBy(() -> parse("--job=a", "--dry-run=maybe")).isInstanceOf(InvalidJobException.class);
        assertThatThrownBy(() -> parse("--job=a", "--mode=FULL", "--mode=INCREMENTAL")).isInstanceOf(InvalidJobException.class);
    }

    @Test
    void listJobsNeedsNoJob() {
        assertThat(parse("--list-jobs").listJobs()).isTrue();
    }
}
