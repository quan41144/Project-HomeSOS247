package com.homesos247.user.staff.service;

import com.homesos247.user.staff.entity.CccdPhotoSide;
import com.homesos247.user.staff.service.impl.CccdCryptoServiceImpl;
import com.homesos247.user.staff.service.impl.CccdTempPhotoStorageImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CccdTempPhotoStorageTest {

    @TempDir
    Path tempDir;

    private final CccdCryptoService crypto = new CccdCryptoServiceImpl(
            Base64.getEncoder().encodeToString(new byte[32]),
            "homesos247_test_cccd_hmac_secret_min_32_bytes_2026");

    @Test
    void savesEncryptedAndDeletesAfterReviewOrExpiry() throws Exception {
        CccdTempPhotoStorage storage = new CccdTempPhotoStorageImpl(tempDir.toString(), crypto);
        UUID staffId = UUID.randomUUID();

        BufferedImage img = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream pngBytes = new ByteArrayOutputStream();
        ImageIO.write(img, "png", pngBytes);

        storage.saveEncrypted(staffId, CccdPhotoSide.FRONT, pngBytes.toByteArray());
        Path encFile = tempDir.resolve(staffId + "_front.enc");
        assertTrue(Files.exists(encFile));
        assertTrue(storage.exists(staffId, CccdPhotoSide.FRONT));

        byte[] decrypted = storage.readDecrypted(staffId, CccdPhotoSide.FRONT);
        assertTrue(decrypted.length > 0);
        // Sanitized output is JPEG (starts with FF D8)
        assertEquals((byte) 0xFF, decrypted[0]);
        assertEquals((byte) 0xD8, decrypted[1]);

        storage.deleteAllForStaff(staffId);
        assertFalse(Files.exists(encFile));

        // Expiry purge test
        UUID expiredId = UUID.randomUUID();
        storage.saveEncrypted(expiredId, CccdPhotoSide.BACK, pngBytes.toByteArray());
        Path expiredFile = tempDir.resolve(expiredId + "_back.enc");
        Files.setLastModifiedTime(expiredFile, FileTime.from(Instant.now().minus(Duration.ofDays(8))));

        int purged = storage.purgeExpired(Duration.ofDays(7));
        assertEquals(1, purged);
        assertFalse(Files.exists(expiredFile));
    }
}
