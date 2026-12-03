package com.realboom.qa.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Test settings. A value is looked up, first match wins:
 * <ol>
 *   <li>environment variable {@code QA_<KEY>} ({@code uam.url} becomes {@code QA_UAM_URL}) - used for secrets and in Jenkins</li>
 *   <li>JVM system property {@code -Duam.url=...}</li>
 *   <li>{@code env/<qa.env>.properties} in the realboom-qa folder (no secrets in there)</li>
 * </ol>
 */
public final class Config {
    private static final Properties FILE = load();

    private Config() {
    }

    public static String env() {
        return System.getProperty("qa.env", "local");
    }

    /** The value, or {@code null} when it is not set anywhere. */
    public static String find(String key) {
        String fromEnv = System.getenv("QA_" + key.toUpperCase().replace('.', '_').replace('-', '_'));
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv.trim();
        }
        String fromProp = System.getProperty(key);
        if (fromProp != null && !fromProp.isBlank()) {
            return fromProp.trim();
        }
        String fromFile = FILE.getProperty(key);
        return fromFile == null || fromFile.isBlank() ? null : fromFile.trim();
    }

    /** The value; fails with a clear message when it is missing. */
    public static String require(String key) {
        String value = find(key);
        if (value == null) {
            throw new IllegalStateException("Missing setting '" + key + "' for environment '" + env()
                    + "'. Set it in env/" + env() + ".properties or as the environment variable QA_"
                    + key.toUpperCase().replace('.', '_').replace('-', '_'));
        }
        return value;
    }

    public static boolean flag(String key, boolean fallback) {
        String value = find(key);
        return value == null ? fallback : Boolean.parseBoolean(value);
    }

    private static Properties load() {
        Properties p = new Properties();
        String root = System.getProperty("qa.root", ".");
        Path file = Path.of(root, "env", env() + ".properties");
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                p.load(in);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read " + file, e);
            }
        }
        return p;
    }
}
