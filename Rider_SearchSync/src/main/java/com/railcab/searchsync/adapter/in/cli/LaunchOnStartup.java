package com.railcab.searchsync.adapter.in.cli;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;

/**
 * Runs the requested jobs when the application starts and reports the result as the process exit code
 * ({@code SpringApplication.exit} asks every {@link ExitCodeGenerator}). Registered only when
 * {@code searchsync.launch.enabled} is true (the default); tests switch it off and call {@link SyncRunner} directly.
 */
public final class LaunchOnStartup implements ApplicationRunner, ExitCodeGenerator {

    private final SyncRunner runner;
    private volatile int exitCode;

    public LaunchOnStartup(SyncRunner runner) {
        this.runner = runner;
    }

    @Override
    public void run(ApplicationArguments args) {
        exitCode = runner.execute(args);
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
