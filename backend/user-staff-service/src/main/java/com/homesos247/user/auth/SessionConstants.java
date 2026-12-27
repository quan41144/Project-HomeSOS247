package com.homesos247.user.auth;

/** Hằng số lý do thu hồi phiên / refresh token để phân biệt xoay vòng và thu hồi chủ động. */
public final class SessionConstants {
    private SessionConstants() {}

    public static final String TOKEN_ROTATED = "TOKEN_ROTATED";
    public static final String USER_LOGOUT = "USER_LOGOUT";
    public static final String USER_LOGOUT_DEVICE = "USER_LOGOUT_DEVICE";
    public static final String USER_LOGOUT_ALL = "USER_LOGOUT_ALL";
    public static final String REPLACED_BY_NEW_DEVICE = "REPLACED_BY_NEW_DEVICE";
    public static final String RELOGIN_SAME_DEVICE = "RELOGIN_SAME_DEVICE";
    public static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";
    public static final String TOKEN_REUSE_DETECTED = "TOKEN_REUSE_DETECTED";
    public static final String ADMIN_LOCKED = "ADMIN_LOCKED";
    public static final String PRIVACY_DELETED = "PRIVACY_DELETED";
}
