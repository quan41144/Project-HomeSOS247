package com.homesos247.common.util;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Semaphore;

/**
 * Làm sạch ảnh phía server: giới hạn 5 MB / 4000x4000 px, decode thu nhỏ bằng
 * source-subsampling và re-encode JPEG (loại bỏ toàn bộ EXIF/metadata, áp
 * Orientation). Tối đa 2 luồng decode đồng thời để không OOM ở heap 224 MB.
 */
public final class ImageSanitizer {
    public static final long MAX_FILE_BYTES = 5L * 1024 * 1024;
    public static final int MAX_DIMENSION = 4000;
    public static final int TARGET_MAX_EDGE = 1600;
    public static final int MAX_CONCURRENCY = 2;
    private static final Set<String> ALLOWED_FORMATS = Set.of("jpeg", "jpg", "png");
    private static final Semaphore DECODE_PERMITS = new Semaphore(MAX_CONCURRENCY, true);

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

            int orientation = JpegExifOrientation.read(rawBytes);
            BufferedImage decoded = decodeSubsampled(rawBytes);
            BufferedImage clean = redraw(decoded, orientation);

            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(1024, Math.min(rawBytes.length, 256 * 1024)));
            if (!ImageIO.write(clean, "jpg", out)) {
                throw new IllegalArgumentException("Máy chủ không có bộ mã hóa JPEG");
            }
            byte[] encoded = out.toByteArray();
            if (encoded.length == 0 || encoded.length > MAX_FILE_BYTES) {
                throw new IllegalArgumentException("Kích thước ảnh sau khi xử lý vượt quá 5 MB");
            }
            return new SanitizedImage(UUID.randomUUID() + ".jpg", "image/jpeg", encoded);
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

    private static BufferedImage decodeSubsampled(byte[] rawBytes) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(rawBytes))) {
            if (input == null) {
                throw new IllegalArgumentException("Không đọc được dữ liệu ảnh");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("Định dạng ảnh không được hỗ trợ (chỉ nhận JPEG/PNG)");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!ALLOWED_FORMATS.contains(format)) {
                    throw new IllegalArgumentException("Định dạng ảnh không được hỗ trợ (chỉ nhận JPEG/PNG)");
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
                    throw new IllegalArgumentException("Độ phân giải ảnh vượt quá 4000x4000 px");
                }

                int maxDim = Math.max(width, height);
                int subsampling = Math.max(1, (maxDim + TARGET_MAX_EDGE - 1) / TARGET_MAX_EDGE);
                var param = reader.getDefaultReadParam();
                if (subsampling > 1) {
                    param.setSourceSubsampling(subsampling, subsampling, 0, 0);
                }
                BufferedImage decoded = reader.read(0, param);
                if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
                    throw new IllegalArgumentException("Dữ liệu ảnh bị hỏng");
                }
                return decoded;
            } catch (IllegalArgumentException ex) {
                throw ex;
            } catch (RuntimeException ex) {
                throw new IllegalArgumentException("Dữ liệu ảnh bị hỏng hoặc không đọc được", ex);
            } finally {
                reader.dispose();
            }
        }
    }

    private static BufferedImage redraw(BufferedImage source, int orientation) {
        int w = source.getWidth();
        int h = source.getHeight();
        boolean swap = orientation >= 5 && orientation <= 8;
        int orientedWidth = swap ? h : w;
        int orientedHeight = swap ? w : h;

        double scale = Math.min(1.0, (double) TARGET_MAX_EDGE / Math.max(orientedWidth, orientedHeight));
        int outWidth = Math.max(1, (int) Math.round(orientedWidth * scale));
        int outHeight = Math.max(1, (int) Math.round(orientedHeight * scale));

        BufferedImage output = new BufferedImage(outWidth, outHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = output.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, outWidth, outHeight);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            AffineTransform oriented = orientationTransform(orientation, w, h);
            AffineTransform transform = AffineTransform.getScaleInstance(scale, scale);
            transform.concatenate(oriented);
            g.drawImage(source, transform, null);
        } finally {
            g.dispose();
        }
        return output;
    }

    /** Ánh xạ toạ độ pixel nguồn sang ảnh đã xoay/lật đúng theo EXIF Orientation 1..8. */
    private static AffineTransform orientationTransform(int orientation, int w, int h) {
        return switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);          // lật ngang
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);         // xoay 180
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);          // lật dọc
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);           // transpose
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);          // xoay 90° CW
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);         // transverse
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);          // xoay 90° CCW
            default -> new AffineTransform();                           // 1: giữ nguyên
        };
    }
}
