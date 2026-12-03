package com.railcab.reports.htmltemplate.adapter.out.render;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import com.railcab.reports.htmltemplate.domain.BundledFontFamilies;

/**
 * The fonts embedded into HTML-template PDFs: Noto Sans (SIL Open Font License 1.1, see
 * {@code src/main/resources/fonts/noto/OFL.txt}) for Latin and for Devanagari, Telugu, Tamil, Kannada, Malayalam and
 * Arabic. They are read from the classpath once and kept in memory (about 1.6 MB); each is registered under a
 * predictable family name that templates use in {@code font-family}, and as a fallback so text in any of these scripts
 * gets a glyph even when the template names another family. Fonts are subset into each PDF.
 */
public final class BundledFonts {

    /** One font face. */
    public record Face(String family, int weight, String resource, byte[] bytes) {
    }

    private static final String FOLDER = "/fonts/noto/";
    private static final int REGULAR = 400;
    private static final int BOLD = 700;

    private final List<Face> faces;

    private BundledFonts(List<Face> faces) {
        this.faces = List.copyOf(faces);
    }

    /**
     * Loads every bundled face from the classpath.
     *
     * @throws UncheckedIOException when a font resource is missing (a packaging error; fails at start-up)
     */
    public static BundledFonts load() {
        List<Face> faces = new ArrayList<>();
        faces.add(face(BundledFontFamilies.LATIN, REGULAR, "NotoSans-Regular.ttf"));
        faces.add(face(BundledFontFamilies.LATIN, BOLD, "NotoSans-Bold.ttf"));
        faces.add(face(BundledFontFamilies.DEVANAGARI, REGULAR, "NotoSansDevanagari-Regular.ttf"));
        faces.add(face(BundledFontFamilies.TELUGU, REGULAR, "NotoSansTelugu-Regular.ttf"));
        faces.add(face(BundledFontFamilies.TAMIL, REGULAR, "NotoSansTamil-Regular.ttf"));
        faces.add(face(BundledFontFamilies.KANNADA, REGULAR, "NotoSansKannada-Regular.ttf"));
        faces.add(face(BundledFontFamilies.MALAYALAM, REGULAR, "NotoSansMalayalam-Regular.ttf"));
        faces.add(face(BundledFontFamilies.ARABIC, REGULAR, "NotoSansArabic-Regular.ttf"));
        return new BundledFonts(faces);
    }

    /** @return every face */
    public List<Face> faces() {
        return faces;
    }

    private static Face face(String family, int weight, String file) {
        String resource = FOLDER + file;
        try (InputStream in = BundledFonts.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new UncheckedIOException(new IOException("Font resource missing: " + resource));
            }
            return new Face(family, weight, resource, in.readAllBytes());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
