package com.homesos247.user.staff.service;

import com.homesos247.user.staff.service.impl.CccdCryptoServiceImpl;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class CccdCryptoServiceTest {

    private static final String TEST_AES_KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String TEST_HMAC = "homesos247_test_cccd_hmac_secret_min_32_bytes_2026";

    private final CccdCryptoService crypto = new CccdCryptoServiceImpl(TEST_AES_KEY, TEST_HMAC);

    @Test
    void encryptsWithRandomIvAndDecryptsBack() {
        String plain = "001201009012";
        String enc1 = crypto.encryptText(plain);
        String enc2 = crypto.encryptText(plain);

        assertNotEquals(enc1, enc2);
        assertEquals(plain, crypto.decryptText(enc1));
        assertEquals(plain, crypto.decryptText(enc2));
    }

    @Test
    void computesDeterministic64HexHmacAndMasksCccd() {
        String h1 = crypto.computeHmac("001201009012");
        String h2 = crypto.computeHmac("001201009012");

        assertEquals(64, h1.length());
        assertEquals(h1, h2);
        assertTrue(h1.matches("^[0-9a-f]{64}$"));
        assertEquals("********9012", crypto.mask("001201009012"));
    }
}
