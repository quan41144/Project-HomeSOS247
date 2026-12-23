package com.homesos247.user.staff.service.impl;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.homesos247.common.util.ImageSanitizer;
import com.homesos247.user.staff.service.AvatarPhotoStorage;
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
public class CloudinaryAvatarPhotoStorageImpl implements AvatarPhotoStorage {

    private final Cloudinary cloudinary;

    @Value("${app.storage.cloudinary.folder-prefix:homesos247}")
    private String folderPrefix = "homesos247";

    @Override
    public String saveSanitized(byte[] rawBytes) {
        ImageSanitizer.SanitizedImage clean = ImageSanitizer.sanitize(rawBytes);
        String publicId = clean.filename().replaceFirst("\\.jpg$", "");
        String folder = folderPrefix + "/avatars";

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = cloudinary.uploader().upload(
                    clean.bytes(),
                    ObjectUtils.asMap(
                            "folder", folder,
                            "public_id", publicId,
                            "resource_type", "image",
                            "overwrite", true
                    )
            );
            return (String) result.get("secure_url");
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể tải ảnh đại diện lên Cloudinary", ex);
        }
    }

    @Override
    public boolean deleteByUrl(String avatarUrl) {
        String marker = folderPrefix + "/avatars/";
        if (avatarUrl == null || !avatarUrl.contains("/" + marker)) {
            return false;
        }
        try {
            int start = avatarUrl.indexOf(marker);
            String pathWithExt = avatarUrl.substring(start).replaceFirst("\\?.*$", "");
            String publicId = pathWithExt.replaceFirst("\\.[^.]+$", "");

            @SuppressWarnings("unchecked")
            Map<String, Object> res = cloudinary.uploader().destroy(
                    publicId, ObjectUtils.asMap("resource_type", "image", "invalidate", true));
            return "ok".equals(res.get("result"));
        } catch (IOException ex) {
            log.warn("Không xóa được ảnh đại diện cũ trên Cloudinary: {}", avatarUrl, ex);
            return false;
        }
    }
}
