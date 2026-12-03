package com.matrimonial.api.service.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Produces a blurred variant of a stored photo for viewers who haven't reached a mutual
 * match yet, using only java.awt/ImageIO - no new dependency. A source image is downscaled
 * to a tiny size then upscaled back with smooth interpolation, which reads as a soft blur.
 * Output is always re-encoded as JPEG regardless of the source format, since blurring
 * already discards fine detail.
 *
 * ImageIO's built-in readers only cover JPEG/PNG/GIF/BMP - WEBP (allowed at upload time,
 * see ProfilePhotoService) can't be decoded here without an additional imaging library, so
 * an undecodable source falls back to a plain generated placeholder rather than failing
 * the request or leaking the real photo.
 */
@Slf4j
@Component
public class PhotoBlurService {

    /** Kept for callers that read it here; the value lives in {@link StorageConstants}. */
    public static final String BLURRED_CONTENT_TYPE = StorageConstants.BLURRED_CONTENT_TYPE;

    public byte[] blur(byte[] original) {
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(original));
            BufferedImage blurred = source != null ? blur(source) : placeholder();
            return encodeJpeg(blurred);
        } catch (IOException e) {
            log.warn("Failed to blur photo, falling back to placeholder: {}", e.getMessage());
            return encodeJpegQuietly(placeholder());
        }
    }

    private BufferedImage blur(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int longestSide = Math.max(width, height);
        int sampleWidth = Math.max(1, width * StorageConstants.BLUR_SAMPLE_SIZE / longestSide);
        int sampleHeight = Math.max(1, height * StorageConstants.BLUR_SAMPLE_SIZE / longestSide);

        Image tiny = source.getScaledInstance(sampleWidth, sampleHeight, Image.SCALE_SMOOTH);
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(tiny, 0, 0, width, height, null);
        g.dispose();
        return result;
    }

    private BufferedImage placeholder() {
        BufferedImage image = new BufferedImage(StorageConstants.BLUR_PLACEHOLDER_SIZE, StorageConstants.BLUR_PLACEHOLDER_SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(200, 200, 200));
        g.fillRect(0, 0, StorageConstants.BLUR_PLACEHOLDER_SIZE, StorageConstants.BLUR_PLACEHOLDER_SIZE);
        g.dispose();
        return image;
    }

    private byte[] encodeJpeg(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, StorageConstants.BLURRED_IMAGE_FORMAT, out);
        return out.toByteArray();
    }

    private byte[] encodeJpegQuietly(BufferedImage image) {
        try {
            return encodeJpeg(image);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode placeholder image", e);
        }
    }
}
