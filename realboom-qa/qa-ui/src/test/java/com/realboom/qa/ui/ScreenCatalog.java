package com.realboom.qa.ui;

import com.realboom.qa.core.IdSource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Reads a screen catalog ({@code data/screens-<app>.csv}: tcId, screenKey, path, labelKey, area[, access[, idSource]]); see scripts/gen-screen-features.mjs. */
public final class ScreenCatalog {
    private ScreenCatalog() {
    }

    /** One screen: its path and its sidebar label key. */
    public record Screen(String path, String label) {
    }

    /** Every screen of several catalogs, in the order given, without the detail pages (they need an id, see {@link IdSource}). */
    public static List<Screen> screens(List<String> resources) {
        return resources.stream().flatMap(r -> screens(r).stream()).toList();
    }

    /** The label of a screen (a detail page by its template path) found in any of the catalogs, or an empty text. */
    public static String labelOf(List<String> resources, String path) {
        return resources.stream().flatMap(r -> all(r).stream()).filter(s -> s.path().equals(path)).map(Screen::label).findFirst().orElse("");
    }

    /** Every screen of the catalog in file order that can be opened as it is: the detail pages (path with {id}) are left out. */
    public static List<Screen> screens(String resource) {
        return all(resource).stream().filter(s -> !s.path().contains(IdSource.PLACEHOLDER)).toList();
    }

    private static List<Screen> all(String resource) {
        List<Screen> list = new ArrayList<>();
        try (InputStream in = ScreenCatalog.class.getResourceAsStream(resource)) {
            assertThat(in).as("the screen list " + resource).isNotNull();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("tcId,")) {
                    continue;
                }
                String[] parts = trimmed.split(",", 6);   // tcId,screenKey,path,labelKey,area[,access]
                list.add(new Screen(parts[2].trim(), parts.length > 3 ? parts[3].trim() : ""));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + resource, e);
        }
        return list;
    }

    /** The label of a screen, or an empty text for a path that is not in the catalog. */
    public static String labelOf(String resource, String path) {
        return all(resource).stream().filter(s -> s.path().equals(path)).map(Screen::label).findFirst().orElse("");
    }
}
