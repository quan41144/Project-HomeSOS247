package com.homesos247.user.shift.service.impl;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.homesos247.common.util.ImageSanitizer;
import com.homesos247.user.shift.service.SelfiePhotoStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "cloudinary")
public class CloudinarySelfiePhotoStorageImpl implements SelfiePhotoStorage {

    private final Cloudinary cloudinary;

    @Value("${app.storage.cloudinary.folder-prefix:homesos247}")
    private String folderPrefix = "homesos247";

    @Override
    public String saveSanitized(byte[] rawBytes) {
        // Chạy qua ImageSanitizer để xóa sạch EXIF & kiểm soát RAM trước khi đẩy lên Cloudinary
        ImageSanitizer.SanitizedImage clean = ImageSanitizer.sanitize(rawBytes);
        String publicId = clean.filename().replaceFirst("\\.jpg$", "");
        String folder = folderPrefix + "/checkins";

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = cloudinary.uploader().upload(
                    clean.bytes(),
                    ObjectUtils.asMap(
                            "folder", folder,
                            "public_id", publicId,
                            "resource_type", "image",
                            // Ảnh Selfie cá nhân lưu dạng authenticated: không truy cập được bằng URL công khai
                            "type", "authenticated",
                            "overwrite", true
                    )
            );
            return (String) result.get("secure_url");
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể tải ảnh Selfie lên Cloudinary", ex);
        }
    }

    @Override
    public boolean deleteByRelativeUrl(String imageUrl) {
        if (imageUrl == null || !imageUrl.contains("/" + folderPrefix + "/checkins/")) {
            return false;
        }
        try {
            // Trích xuất public_id từ secure_url: .../homesos247/checkins/<uuid>.jpg -> homesos247/checkins/<uuid>
            String marker = folderPrefix + "/checkins/";
            int start = imageUrl.indexOf(marker);
            String pathWithExt = imageUrl.substring(start).replaceFirst("\\?.*$", "");
            String publicId = pathWithExt.replaceFirst("\\.[^.]+$", "");

            @SuppressWarnings("unchecked")
            Map<String, Object> res = cloudinary.uploader().destroy(
                    publicId,
                    ObjectUtils.asMap(
                            "resource_type", "image",
                            "type", "authenticated",
                            "invalidate", true));
            Object result = res.get("result");
            // "not found" = ảnh đã không còn trên Cloudinary (đã sạch, an toàn để đánh dấu purge)
            return "ok".equals(result) || "not found".equals(result);
        } catch (IOException ex) {
            log.warn("Không xóa được ảnh Selfie quá hạn trên Cloudinary: {}", imageUrl, ex);
            return false;
        }
    }
}
