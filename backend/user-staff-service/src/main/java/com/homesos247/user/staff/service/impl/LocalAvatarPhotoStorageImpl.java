package com.homesos247.user.staff.service.impl;

import com.homesos247.common.util.ImageSanitizer;
import com.homesos247.user.staff.service.AvatarPhotoStorage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.*;

@Slf4j
@Service
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalAvatarPhotoStorageImpl implements AvatarPhotoStorage {

    private static final String URL_PREFIX = "/uploads/avatars/";
    private final Path avatarsDir;

    public LocalAvatarPhotoStorageImpl(
            @Value("${app.storage.uploads-dir:./data/uploads}") String uploadsDir) {
        this.avatarsDir = Paths.get(uploadsDir, "avatars").toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.avatarsDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể tạo thư mục ảnh đại diện: " + this.avatarsDir, ex);
        }
    }

    @Override
    public String saveSanitized(byte[] rawBytes) {
        ImageSanitizer.SanitizedImage clean = ImageSanitizer.sanitize(rawBytes);
        Path target = avatarsDir.resolve(clean.filename()).normalize();
        if (!target.startsWith(avatarsDir)) {
            throw new IllegalArgumentException("Tên tệp không hợp lệ");
        }
        try {
            Files.write(target, clean.bytes(), StandardOpenOption.CREATE_NEW);
            return URL_PREFIX + clean.filename();
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể lưu ảnh đại diện", ex);
        }
    }

    @Override
    public boolean deleteByUrl(String avatarUrl) {
        if (avatarUrl == null || !avatarUrl.startsWith(URL_PREFIX)) {
            return false;
        }
        String fileName = avatarUrl.substring(URL_PREFIX.length());
        Path target = avatarsDir.resolve(fileName).normalize();
        if (!target.startsWith(avatarsDir)) {
            return false;
        }
        try {
            return Files.deleteIfExists(target);
        } catch (IOException ex) {
            log.warn("Không xóa được ảnh đại diện cũ: {}", fileName, ex);
            return false;
        }
    }
}
