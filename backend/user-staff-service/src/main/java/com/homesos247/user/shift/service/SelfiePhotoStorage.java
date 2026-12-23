package com.homesos247.user.shift.service;

public interface SelfiePhotoStorage {
    String saveSanitized(byte[] rawBytes);
    boolean deleteByRelativeUrl(String relativeUrl);
}
