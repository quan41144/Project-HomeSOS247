package com.homesos247.user.shift.service.impl;

import com.homesos247.common.util.ImageSanitizer;
import com.homesos247.user.shift.service.SelfiePhotoStorage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.*;

@Slf4j
@Service
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local", matchIfMissing = true)
public class SelfiePhotoStorageImpl implements SelfiePhotoStorage {

    private final Path checkinsDir;

    public SelfiePhotoStorageImpl(@Value("${app.storage.uploads-dir:./data/uploads}") String uploadsDir) {
        this.checkinsDir = Paths.get(uploadsDir, "checkins").toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.checkinsDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể tạo thư mục ảnh Selfie: " + this.checkinsDir, ex);
        }
    }

    @Override
    public String saveSanitized(byte[] rawBytes) {
        ImageSanitizer.SanitizedImage clean = ImageSanitizer.sanitize(rawBytes);
        Path target = checkinsDir.resolve(clean.filename()).normalize();
        if (!target.startsWith(checkinsDir)) {
            throw new IllegalArgumentException("Tên tệp không hợp lệ");
        }
        try {
            Files.write(target, clean.bytes(), StandardOpenOption.CREATE_NEW);
            return "/uploads/checkins/" + clean.filename();
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể lưu ảnh Selfie check-in", ex);
        }
    }

    @Override
    public boolean deleteByRelativeUrl(String relativeUrl) {
        if (relativeUrl == null || !relativeUrl.startsWith("/uploads/checkins/")) {
            return false;
        }
        String fileName = relativeUrl.substring("/uploads/checkins/".length());
        Path target = checkinsDir.resolve(fileName).normalize();
        if (!target.startsWith(checkinsDir)) {
            return false;
        }
        try {
            if (!Files.exists(target)) {
                return true; // ảnh đã không còn trên đĩa -> storage đã sạch, an toàn để đánh dấu đã purge
            }
            Files.delete(target);
            return true;
        } catch (java.nio.file.NoSuchFileException ex) {
            return true;
        } catch (IOException ex) {
            log.warn("Không xóa được ảnh Selfie quá hạn: {}", fileName, ex);
            return false;
        }
    }
}
