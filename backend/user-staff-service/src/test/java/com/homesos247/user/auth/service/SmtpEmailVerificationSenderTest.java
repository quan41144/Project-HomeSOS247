package com.homesos247.user.auth.service;

import com.homesos247.user.auth.service.impl.SmtpEmailVerificationSender;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SmtpEmailVerificationSenderTest {

    @Test
    void sendVerificationCodeUsesConfiguredFromAndIncludesCodeAndTtl() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        SmtpEmailVerificationSender sender =
                new SmtpEmailVerificationSender(mailSender, "no-reply@homesos247.vn");

        sender.sendVerificationCode("user@example.com", "654321", Duration.ofMinutes(10));

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertEquals("no-reply@homesos247.vn", message.getFrom());
        assertArrayEquals(new String[]{"user@example.com"}, message.getTo());
        assertTrue(message.getSubject().contains("HomeSOS 247"));
        assertTrue(message.getText().contains("654321"));
        assertTrue(message.getText().contains("10 phút"));
    }
}
