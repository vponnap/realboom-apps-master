package com.matrimonial.api.util;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.OptionalLong;

/**
 * A difference hash of a picture: it is scaled to 9 by 8 grey pixels and each pixel is compared with its right neighbour, giving 64 bits.
 * The same picture re-saved, resized or lightly recompressed gives (almost) the same hash. It does not survive crops or rotations.
 * Pure and stateless.
 */
public final class PhotoHasher {

    private static final int WIDTH = 9;
    private static final int HEIGHT = 8;
    /** Bits per band when a hash is split into four bands. */
    public static final int BAND_BITS = 16;
    public static final int BANDS = 4;

    private PhotoHasher() {
    }

    /** The hash of the picture, or empty when the bytes are not a picture this JVM can read (for example WebP). */
    public static OptionalLong dHash(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length == 0) {
            return OptionalLong.empty();
        }
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (source == null) {
                return OptionalLong.empty();
            }
            BufferedImage small = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_BYTE_GRAY);
            Graphics2D graphics = small.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(source, 0, 0, WIDTH, HEIGHT, null);
            } finally {
                graphics.dispose();
            }
            long hash = 0L;
            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < HEIGHT; x++) {
                    boolean brighter = small.getRaster().getSample(x, y, 0) > small.getRaster().getSample(x + 1, y, 0);
                    hash = (hash << 1) | (brighter ? 1L : 0L);
                }
            }
            return OptionalLong.of(hash);
        } catch (IOException | RuntimeException e) {
            return OptionalLong.empty();
        }
    }

    /** How many bits differ between two hashes. */
    public static int distance(long a, long b) {
        return Long.bitCount(a ^ b);
    }

    /** One 16-bit band (0 to 3) of a hash. */
    public static int band(long hash, int index) {
        return (int) ((hash >>> (BAND_BITS * index)) & 0xFFFFL);
    }
}
