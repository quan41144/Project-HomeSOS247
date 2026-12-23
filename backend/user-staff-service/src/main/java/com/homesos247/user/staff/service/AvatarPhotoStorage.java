package com.homesos247.user.staff.service;

public interface AvatarPhotoStorage {
    String saveSanitized(byte[] rawBytes);
    boolean deleteByUrl(String avatarUrl);
}
