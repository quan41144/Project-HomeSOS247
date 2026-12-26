package com.homesos247.common.util;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ImageSanitizerTest {

    @Test
    void rejectsNullEmptyOversizeAndNonImageInputs() {
        assertThrows(IllegalArgumentException.class, () -> ImageSanitizer.sanitize(null));
        assertThrows(IllegalArgumentException.class, () -> ImageSanitizer.sanitize(new byte[0]));
        assertThrows(IllegalArgumentException.class,
                () -> ImageSanitizer.sanitize(new byte[(int) ImageSanitizer.MAX_FILE_BYTES + 1]));
        assertThrows(IllegalArgumentException.class,
                () -> ImageSanitizer.sanitize("not-an-image".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void rejectsResolutionAbove4000AndAcceptsBoundary() throws Exception {
        byte[] tooWide = jpeg(solidImage(4001, 8, Color.BLUE));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> ImageSanitizer.sanitize(tooWide));
        assertTrue(ex.getMessage().contains("4000x4000"));

        byte[] boundary = jpeg(solidImage(4000, 8, Color.GREEN));
        ImageSanitizer.SanitizedImage result = ImageSanitizer.sanitize(boundary);
        assertTrue(result.bytes().length <= ImageSanitizer.MAX_FILE_BYTES);
        assertTrue(result.filename().endsWith(".jpg"));
        assertEquals("image/jpeg", result.contentType());
    }

    @Test
    void downsizesToMaxEdge1600AndKeepsAspectRatio() throws Exception {
        byte[] source = jpeg(solidImage(3200, 1600, Color.ORANGE));
        ImageSanitizer.SanitizedImage result = ImageSanitizer.sanitize(source);

        BufferedImage out = ImageIO.read(new java.io.ByteArrayInputStream(result.bytes()));
        assertNotNull(out);
        assertTrue(Math.max(out.getWidth(), out.getHeight()) <= ImageSanitizer.TARGET_MAX_EDGE);
        assertEquals(1600, out.getWidth());
        assertEquals(800, out.getHeight());
    }

    @Test
    void acceptsPngWithAlphaAndReencodesAsOpaqueJpeg() throws Exception {
        BufferedImage source = new BufferedImage(320, 200, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = source.createGraphics();
        g.setColor(new Color(255, 0, 0, 128));
        g.fillRect(0, 0, 320, 200);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(source, "png", out));

        ImageSanitizer.SanitizedImage result = ImageSanitizer.sanitize(out.toByteArray());
        assertEquals("image/jpeg", result.contentType());
        BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(result.bytes()));
        assertNotNull(decoded);
        assertEquals(320, decoded.getWidth());
        assertEquals(200, decoded.getHeight());
    }

    @Test
    void removesExifMetadataAndAppliesOrientation6() throws Exception {
        BufferedImage source = new BufferedImage(16, 8, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = source.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 8, 4);
        g.setColor(Color.GREEN);
        g.fillRect(8, 0, 8, 4);
        g.setColor(Color.BLUE);
        g.fillRect(0, 4, 8, 4);
        g.setColor(Color.WHITE);
        g.fillRect(8, 4, 8, 4);
        g.dispose();

        byte[] raw = jpeg(source);
        byte[] withExif = injectExifOrientation(raw, 6);
        assertEquals(6, JpegExifOrientation.read(withExif));

        ImageSanitizer.SanitizedImage result = ImageSanitizer.sanitize(withExif);
        assertFalse(containsAscii(result.bytes(), "Exif"), "EXIF APP1 must be stripped");

        BufferedImage out = ImageIO.read(new java.io.ByteArrayInputStream(result.bytes()));
        assertNotNull(out);
        assertEquals(8, out.getWidth());
        assertEquals(16, out.getHeight());

        assertColor(out.getRGB(2, 4), 0, 0, 255);     // BLUE -> top-left
        assertColor(out.getRGB(6, 4), 255, 0, 0);     // RED -> top-right
        assertColor(out.getRGB(2, 12), 255, 255, 255); // WHITE -> bottom-left
        assertColor(out.getRGB(6, 12), 0, 255, 0);    // GREEN -> bottom-right
    }

    @Test
    void parallelSanitizeCompletesSafely() throws Exception {
        byte[] source = jpeg(solidImage(800, 600, Color.CYAN));
        int jobs = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(jobs);
        try {
            List<Callable<ImageSanitizer.SanitizedImage>> tasks = new ArrayList<>();
            for (int i = 0; i < jobs; i++) {
                tasks.add(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    return ImageSanitizer.sanitize(source);
                });
            }
            List<Future<ImageSanitizer.SanitizedImage>> futures = new ArrayList<>();
            for (Callable<ImageSanitizer.SanitizedImage> task : tasks) {
                futures.add(pool.submit(task));
            }
            start.countDown();
            for (Future<ImageSanitizer.SanitizedImage> future : futures) {
                ImageSanitizer.SanitizedImage result = future.get(15, TimeUnit.SECONDS);
                assertNotNull(result);
                assertEquals("image/jpeg", result.contentType());
                assertTrue(result.bytes().length > 0);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static BufferedImage solidImage(int width, int height, Color color) {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, width, height);
        g.dispose();
        return img;
    }

    private static byte[] jpeg(BufferedImage image) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "jpg", out));
        return out.toByteArray();
    }

    private static byte[] injectExifOrientation(byte[] jpeg, int orientation) {
        ByteBuffer tiff = ByteBuffer.allocate(26).order(ByteOrder.LITTLE_ENDIAN);
        tiff.put((byte) 'I').put((byte) 'I');
        tiff.putShort((short) 42);
        tiff.putInt(8);
        tiff.putShort((short) 1);
        tiff.putShort((short) 0x0112);
        tiff.putShort((short) 3);
        tiff.putInt(1);
        tiff.putShort((short) orientation);
        tiff.putShort((short) 0);
        tiff.putInt(0);

        byte[] exifHeader = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);
        int segmentLength = 2 + exifHeader.length + tiff.capacity();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2); // SOI
        out.write(0xFF);
        out.write(0xE1);
        out.write((segmentLength >> 8) & 0xFF);
        out.write(segmentLength & 0xFF);
        out.write(exifHeader, 0, exifHeader.length);
        out.write(tiff.array(), 0, tiff.capacity());
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    private static boolean containsAscii(byte[] haystack, String needle) {
        byte[] target = needle.getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i <= haystack.length - target.length; i++) {
            for (int j = 0; j < target.length; j++) {
                if (haystack[i + j] != target[j]) continue outer;
            }
            return true;
        }
        return false;
    }

    private static void assertColor(int rgb, int r, int g, int b) {
        int actualR = (rgb >> 16) & 0xFF;
        int actualG = (rgb >> 8) & 0xFF;
        int actualB = rgb & 0xFF;
        if (r > 128) assertTrue(actualR > 180, "expected red-dominant, got " + actualR + "," + actualG + "," + actualB);
        else assertTrue(actualR < 80, "expected red low, got " + actualR + "," + actualG + "," + actualB);
        if (g > 128) assertTrue(actualG > 180, "expected green-dominant, got " + actualR + "," + actualG + "," + actualB);
        else assertTrue(actualG < 80, "expected green low, got " + actualR + "," + actualG + "," + actualB);
        if (b > 128) assertTrue(actualB > 180, "expected blue-dominant, got " + actualR + "," + actualG + "," + actualB);
        else assertTrue(actualB < 80, "expected blue low, got " + actualR + "," + actualG + "," + actualB);
    }
}
