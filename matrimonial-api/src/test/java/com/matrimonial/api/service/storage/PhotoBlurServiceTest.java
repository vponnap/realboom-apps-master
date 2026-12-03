package com.matrimonial.api.service.storage;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class PhotoBlurServiceTest {

    private final PhotoBlurService photoBlurService = new PhotoBlurService();

    private byte[] realJpeg(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, width / 2, height);
        g.setColor(Color.BLUE);
        g.fillRect(width / 2, 0, width - width / 2, height);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }

    @Test
    void blurReturnsDecodableJpegWithSameDimensionsAsSource() throws IOException {
        byte[] original = realJpeg(200, 100);

        byte[] blurred = photoBlurService.blur(original);

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(blurred));
        assertThat(decoded).isNotNull();
        assertThat(decoded.getWidth()).isEqualTo(200);
        assertThat(decoded.getHeight()).isEqualTo(100);
    }

    @Test
    void blurProducesDifferentBytesThanOriginal() throws IOException {
        byte[] original = realJpeg(200, 100);

        byte[] blurred = photoBlurService.blur(original);

        assertThat(blurred).isNotEqualTo(original);
    }

    @Test
    void blurFallsBackToPlaceholderForUndecodableInput() throws IOException {
        byte[] garbage = "not a real image, e.g. a webp ImageIO can't decode".getBytes();

        byte[] result = photoBlurService.blur(garbage);

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(result));
        assertThat(decoded).isNotNull();
    }
}
