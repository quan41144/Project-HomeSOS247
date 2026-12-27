package com.homesos247.user.auth.service.impl;

import com.homesos247.user.auth.service.EmailVerificationSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Gửi mã xác minh email thật qua SMTP (cần cấu hình MAIL_HOST/MAIL_USERNAME/MAIL_PASSWORD/MAIL_FROM). */
@Component
@ConditionalOnProperty(prefix = "app.email", name = "provider", havingValue = "smtp")
public class SmtpEmailVerificationSender implements EmailVerificationSender {

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpEmailVerificationSender(
            JavaMailSender mailSender,
            @Value("${app.email.from:no-reply@homesos247.vn}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void sendVerificationCode(String email, String code, Duration ttl) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject("HomeSOS 247 - Mã xác minh email");
        message.setText(
                "Xin chào,\n\n"
                        + "Mã xác minh tài khoản HomeSOS 247 của bạn là: " + code + "\n"
                        + "Mã có hiệu lực trong " + ttl.toMinutes() + " phút. Không chia sẻ mã này cho bất kỳ ai.\n\n"
                        + "Nếu bạn không tạo tài khoản HomeSOS 247, vui lòng bỏ qua email này.\n"
        );
        mailSender.send(message);
    }
}
