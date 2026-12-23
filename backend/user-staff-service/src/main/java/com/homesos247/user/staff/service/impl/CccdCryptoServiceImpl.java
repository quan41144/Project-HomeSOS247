package com.homesos247.user.staff.service.impl;

import com.homesos247.user.staff.service.CccdCryptoService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class CccdCryptoServiceImpl implements CccdCryptoService {

    private static final String AES_GCM = "AES/GCM/NoPadding";
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;

    private final SecretKey aesKey;
    private final SecretKey hmacKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public CccdCryptoServiceImpl(
            @Value("${app.security.cccd-encryption-key-base64}") String aesKeyBase64,
            @Value("${app.security.cccd-hmac-secret}") String hmacSecret) {
        byte[] decodedAes = Base64.getDecoder().decode(aesKeyBase64.trim());
        if (decodedAes.length != 32) {
            throw new IllegalArgumentException("CCCD_ENCRYPTION_KEY_BASE64 must decode to exactly 32 bytes (AES-256)");
        }
        byte[] hmacBytes = hmacSecret.getBytes(StandardCharsets.UTF_8);
        if (hmacBytes.length < 32) {
            throw new IllegalArgumentException("CCCD_HMAC_SECRET must be at least 32 bytes");
        }
        this.aesKey = new SecretKeySpec(decodedAes, "AES");
        this.hmacKey = new SecretKeySpec(hmacBytes, HMAC_SHA256);
    }

    @Override
    public String encryptText(String plainText) {
        byte[] encrypted = encryptBytes(plainText.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(encrypted);
    }

    @Override
    public String decryptText(String cipherBase64) {
        byte[] decoded = Base64.getDecoder().decode(cipherBase64);
        return new String(decryptBytes(decoded), StandardCharsets.UTF_8);
    }

    @Override
    public byte[] encryptBytes(byte[] plainBytes) {
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] cipherText = cipher.doFinal(plainBytes);

            return ByteBuffer.allocate(iv.length + cipherText.length)
                    .put(iv)
                    .put(cipherText)
                    .array();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không thể mã hóa dữ liệu CCCD", ex);
        }
    }

    @Override
    public byte[] decryptBytes(byte[] ivAndCipherText) {
        if (ivAndCipherText == null || ivAndCipherText.length <= IV_LENGTH_BYTES) {
            throw new IllegalArgumentException("Dữ liệu mã hóa không hợp lệ");
        }
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            byte[] cipherText = new byte[ivAndCipherText.length - IV_LENGTH_BYTES];
            System.arraycopy(ivAndCipherText, 0, iv, 0, IV_LENGTH_BYTES);
            System.arraycopy(ivAndCipherText, IV_LENGTH_BYTES, cipherText, 0, cipherText.length);

            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return cipher.doFinal(cipherText);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không thể giải mã dữ liệu CCCD", ex);
        }
    }

    @Override
    public String computeHmac(String rawCccd) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(hmacKey);
            return HexFormat.of().formatHex(mac.doFinal(rawCccd.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không thể tính HMAC CCCD", ex);
        }
    }

    @Override
    public String mask(String rawCccd) {
        if (rawCccd == null || rawCccd.length() < 4) {
            return "****";
        }
        return "*".repeat(rawCccd.length() - 4) + rawCccd.substring(rawCccd.length() - 4);
    }
}
