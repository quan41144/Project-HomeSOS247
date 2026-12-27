package com.homesos247.user.staff.service;

import com.homesos247.user.staff.dto.StaffDtos.*;
import com.homesos247.user.staff.entity.CccdPhotoSide;
import com.homesos247.user.staff.entity.CccdStatus;
import com.homesos247.user.staff.entity.EmploymentStatus;

import java.util.List;
import java.util.UUID;

public interface StaffService {
    CreateStaffResponse createStaff(CreateStaffRequest req);
    List<StaffProfileResponse> listStaff(CccdStatus cccdStatus, EmploymentStatus employmentStatus);
    StaffProfileResponse getProfile(UUID staffUserId);
    StaffProfileResponse updateStaff(UUID staffUserId, UpdateStaffRequest req);
    StaffProfileResponse updateMyProfile(UUID staffUserId, StaffSelfProfileRequest req);
    StaffProfileResponse submitMyCccd(UUID staffUserId, SubmitCccdRequest req);
    StaffProfileResponse updateAvatar(UUID staffUserId, byte[] rawBytes);
    void uploadTempCccdPhoto(UUID staffUserId, CccdPhotoSide side, byte[] rawBytes);
    byte[] getDecryptedTempCccdPhoto(UUID adminUserId, UUID staffUserId, CccdPhotoSide side);
    RevealCccdResponse revealCccd(UUID adminUserId, UUID staffUserId, RevealCccdRequest req);
    StaffProfileResponse reviewCccd(UUID adminUserId, UUID staffUserId, ReviewCccdRequest req);
    StaffProfileResponse lockStaff(UUID adminUserId, UUID staffUserId, LockStaffRequest req);
    StaffProfileResponse unlockStaff(UUID adminUserId, UUID staffUserId);
    StaffDispatchProjection getDispatchProjection(UUID staffUserId);
}
