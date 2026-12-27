package com.homesos247.user.auth.service;

import com.homesos247.user.auth.entity.User;

/** Xác minh email tài khoản (thay cho SMS OTP): phát mã, gửi lại, xác nhận mã. */
public interface EmailVerificationService {
    /** Phát mã mới + gửi email; vô hiệu hóa các mã chưa dùng trước đó. Gọi trong transaction hiện có. */
    void issueVerificationCode(User user, String email);

    /** Gửi lại mã theo email (chống dò tài khoản: email không tồn tại/đã xác minh trả về im lặng). */
    void resendVerificationCode(String email);

    /** Xác nhận mã và đánh dấu email_verified=true; trả về user đã xác minh. */
    User verifyEmail(String email, String code);
}
