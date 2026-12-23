package com.homesos247.user.staff.service.impl;

import com.homesos247.common.util.ImageSanitizer;
import com.homesos247.user.staff.entity.CccdPhotoSide;
import com.homesos247.user.staff.service.CccdCryptoService;
import com.homesos247.user.staff.service.CccdTempPhotoStorage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;

@Slf4j
@Service
public class CccdTempPhotoStorageImpl implements CccdTempPhotoStorage {

    private final Path rootDir;
    private final CccdCryptoService cryptoService;

    public CccdTempPhotoStorageImpl(
            @Value("${app.storage.cccd-temp-dir}") String tempDir,
            CccdCryptoService cryptoService) {
        this.rootDir = Paths.get(tempDir).toAbsolutePath().normalize();
        this.cryptoService = cryptoService;
        try {
            Files.createDirectories(this.rootDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể khởi tạo thư mục tạm ảnh CCCD: " + this.rootDir, ex);
        }
    }

    @Override
    public void saveEncrypted(UUID staffUserId, CccdPhotoSide side, byte[] rawImageBytes) {
        // 1. Làm sạch & xóa EXIF qua ImageSanitizer (chặn file >5MB, >4000x4000, giới hạn RAM)
        ImageSanitizer.SanitizedImage clean = ImageSanitizer.sanitize(rawImageBytes);
        // 2. Mã hóa AES-256-GCM trước khi ghi xuống vùng tạm ngoài /uploads
        byte[] encrypted = cryptoService.encryptBytes(clean.bytes());

        Path target = resolveSafePath(staffUserId, side);
        try {
            Files.write(target, encrypted, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể lưu ảnh CCCD tạm", ex);
        }
    }

    @Override
    public byte[] readDecrypted(UUID staffUserId, CccdPhotoSide side) {
        Path target = resolveSafePath(staffUserId, side);
        if (!Files.exists(target)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ảnh CCCD tạm không tồn tại hoặc đã bị tự động xóa");
        }
        try {
            byte[] encrypted = Files.readAllBytes(target);
            return cryptoService.decryptBytes(encrypted);
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể đọc ảnh CCCD tạm", ex);
        }
    }

    @Override
    public boolean exists(UUID staffUserId, CccdPhotoSide side) {
        return Files.exists(resolveSafePath(staffUserId, side));
    }

    /** Gọi ngay sau khi Admin duyệt APPROVED hoặc REJECTED */
    @Override
    public void deleteAllForStaff(UUID staffUserId) {
        for (CccdPhotoSide side : CccdPhotoSide.values()) {
            Path target = resolveSafePath(staffUserId, side);
            try {
                if (Files.deleteIfExists(target)) {
                    log.info("Deleted temporary encrypted CCCD photo: {}", target.getFileName());
                }
            } catch (IOException ex) {
                log.warn("Failed to delete temp CCCD photo {}", target.getFileName(), ex);
            }
        }
    }

    /** Dọn toàn bộ ảnh CCCD tạm đã quá hạn (mặc định 7 ngày) */
    @Override
    public int purgeExpired(Duration maxAge) {
        Instant cutoff = Instant.now().minus(maxAge);
        int deleted = 0;
        try (Stream<Path> files = Files.list(rootDir)) {
            for (Path path : files.toList()) {
                if (!Files.isRegularFile(path) || !path.getFileName().toString().endsWith(".enc")) {
                    continue;
                }
                Instant modified = Files.getLastModifiedTime(path).toInstant();
                if (modified.isBefore(cutoff) && Files.deleteIfExists(path)) {
                    deleted++;
                }
            }
        } catch (IOException ex) {
            log.error("Error purging expired temp CCCD photos", ex);
        }
        return deleted;
    }

    private Path resolveSafePath(UUID staffUserId, CccdPhotoSide side) {
        String filename = staffUserId + "_" + side.name().toLowerCase() + ".enc";
        Path resolved = rootDir.resolve(filename).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new IllegalArgumentException("Đường dẫn tệp không hợp lệ");
        }
        return resolved;
    }
}
