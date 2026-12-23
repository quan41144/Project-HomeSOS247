package com.homesos247.common.util;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;

public final class ImageSanitizer {
    public static final long MAX_FILE_BYTES = 5L * 1024 * 1024; // 5 MB
    public static final int MAX_DIMENSION = 4000;
    public static final int TARGET_MAX_EDGE = 1600;
    private static final Set<String> ALLOWED_FORMATS = Set.of("jpeg", "jpg", "png", "webp");
    private static final Semaphore DECODE_PERMITS = new Semaphore(2);

    private ImageSanitizer() {}

    public record SanitizedImage(String filename, String contentType, byte[] bytes) {}

    public static SanitizedImage sanitize(byte[] rawBytes) {
        if (rawBytes == null || rawBytes.length == 0 || rawBytes.length > MAX_FILE_BYTES) {
            throw new IllegalArgumentException("Ảnh không hợp lệ hoặc vượt quá 5 MB");
        }

        boolean acquired = false;
        try {
            DECODE_PERMITS.acquire();
            acquired = true;

            String format;
            int width;
            int height;
            try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(rawBytes))) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
                if (!readers.hasNext()) {
                    throw new IllegalArgumentException("Định dạng ảnh không được hỗ trợ");
                }
                ImageReader reader = readers.next();
                try {
                    format = reader.getFormatName().toLowerCase();
                    if (!ALLOWED_FORMATS.contains(format)) {
                        throw new IllegalArgumentException("Chỉ chấp nhận JPG, PNG, WEBP");
                    }
                    reader.setInput(iis, true, true);
                    width = reader.getWidth(0);
                    height = reader.getHeight(0);
                    if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
                        throw new IllegalArgumentException("Độ phân giải vượt quá 4000x4000 px");
                    }
                } finally {
                    reader.dispose();
                }
            }

            BufferedImage original = ImageIO.read(new ByteArrayInputStream(rawBytes));
            if (original == null) {
                throw new IllegalArgumentException("Không thể giải mã tệp ảnh");
            }

            double scale = Math.min(1.0, (double) TARGET_MAX_EDGE / Math.max(width, height));
            int outW = Math.max(1, (int) Math.round(width * scale));
            int outH = Math.max(1, (int) Math.round(height * scale));

            // Vẽ lại sang BufferedImage mới (RGB) -> xóa sạch EXIF & metadata ẩn
            BufferedImage clean = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = clean.createGraphics();
            try {
                g2d.setColor(Color.WHITE);
                g2d.fillRect(0, 0, outW, outH);
                g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2d.drawImage(original, 0, 0, outW, outH, null);
            } finally {
                g2d.dispose();
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(clean, "jpg", baos);
            return new SanitizedImage(UUID.randomUUID() + ".jpg", "image/jpeg", baos.toByteArray());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Bị gián đoạn khi xử lý ảnh", ex);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Lỗi xử lý tệp ảnh", ex);
        } finally {
            if (acquired) {
                DECODE_PERMITS.release();
            }
        }
    }
}
