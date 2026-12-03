package com.railcab.searchsync.adapter.in.cli;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.RunOptions;
import com.railcab.searchsync.domain.job.SyncMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.ApplicationArguments;

/** Turns the launch arguments into a {@link LaunchRequest}; any malformed value is an {@link InvalidJobException} (exit 2). */
public final class ArgumentParser {

    private ArgumentParser() {
    }

    /** Parses the arguments. */
    public static LaunchRequest parse(ApplicationArguments args) {
        boolean list = flag(args, CliConstants.OPT_LIST_JOBS);
        List<String> jobs = args.containsOption(CliConstants.OPT_JOB)
                ? args.getOptionValues(CliConstants.OPT_JOB).stream().flatMap(v -> Arrays.stream(v.split(",")))
                        .map(String::trim).filter(v -> !v.isEmpty()).toList()
                : List.of();
        if (jobs.isEmpty() && !list) {
            throw new InvalidJobException("--job=<name>[,<name>] is required (or --list-jobs)");
        }
        SyncMode mode = SyncMode.FULL;
        String modeValue = single(args, CliConstants.OPT_MODE);
        if (modeValue != null) {
            try {
                mode = SyncMode.valueOf(modeValue.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new InvalidJobException("--mode must be one of " + Arrays.toString(SyncMode.values()));
            }
        }
        RunOptions options = new RunOptions(mode, flag(args, CliConstants.OPT_DRY_RUN),
                instant(single(args, CliConstants.OPT_FROM), CliConstants.OPT_FROM),
                instant(single(args, CliConstants.OPT_TO), CliConstants.OPT_TO),
                single(args, CliConstants.OPT_TENANT), flag(args, CliConstants.OPT_CONFIRM),
                single(args, CliConstants.OPT_RUN_KEY));
        return new LaunchRequest(jobs, options, list);
    }

    private static String single(ApplicationArguments args, String name) {
        List<String> values = args.getOptionValues(name);
        if (values == null || values.isEmpty()) {
            return null;
        }
        if (values.size() > 1) {
            throw new InvalidJobException("--" + name + " was given more than once");
        }
        return values.get(0);
    }

    /** A flag: present without a value, or with true/false. */
    private static boolean flag(ApplicationArguments args, String name) {
        if (!args.containsOption(name)) {
            return false;
        }
        List<String> values = args.getOptionValues(name);
        if (values == null || values.isEmpty() || values.get(0).isBlank()) {
            return true;
        }
        String value = values.get(0).trim().toLowerCase(Locale.ROOT);
        if (!value.equals("true") && !value.equals("false")) {
            throw new InvalidJobException("--" + name + " must be true or false");
        }
        return Boolean.parseBoolean(value);
    }

    /** An instant, or a date meaning the start of that day in UTC. */
    private static Instant instant(String value, String name) {
        if (value == null) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ignored) {
            // try a plain date
        }
        try {
            return LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (DateTimeParseException e) {
            throw new InvalidJobException("--" + name + " must be an ISO-8601 instant or date but was '" + value + "'");
        }
    }
}
