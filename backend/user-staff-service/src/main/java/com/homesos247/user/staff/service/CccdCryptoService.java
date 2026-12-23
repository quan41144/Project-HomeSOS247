package com.homesos247.user.staff.service;

public interface CccdCryptoService {
    String encryptText(String plainText);
    String decryptText(String cipherBase64);
    byte[] encryptBytes(byte[] plainBytes);
    byte[] decryptBytes(byte[] ivAndCipherText);
    String computeHmac(String rawCccd);
    String mask(String rawCccd);
}
