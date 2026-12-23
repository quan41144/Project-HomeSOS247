package com.homesos247.user.staff.service;

import com.homesos247.user.staff.entity.CccdPhotoSide;

import java.time.Duration;
import java.util.UUID;

public interface CccdTempPhotoStorage {
    void saveEncrypted(UUID staffUserId, CccdPhotoSide side, byte[] rawImageBytes);
    byte[] readDecrypted(UUID staffUserId, CccdPhotoSide side);
    boolean exists(UUID staffUserId, CccdPhotoSide side);
    void deleteAllForStaff(UUID staffUserId);
    int purgeExpired(Duration maxAge);
}
