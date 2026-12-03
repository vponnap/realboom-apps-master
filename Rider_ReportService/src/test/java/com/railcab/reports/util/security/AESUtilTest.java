package com.railcab.reports.util.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.railcab.reports.security.exception.CryptoOperationException;

class AESUtilTest {

    private static final String KEY_A = Base64.getEncoder().encodeToString("0123456789abcdef".getBytes());
    private static final String KEY_B = Base64.getEncoder().encodeToString("fedcba9876543210".getBytes());

    private AESUtil util;

    @BeforeEach
    void setUp() {
        util = new AESUtil();
        util.AesKey = KEY_A;
        util.key = "secret";
        ReflectionTestUtils.setField(util, "legacyAesKeyBase64", KEY_A);
    }

    @Test
    void staticEncryptionRoundTripsAndUsesRandomIvs() {
        String one = AESUtil.encrypt("hello", KEY_A);
        String two = AESUtil.encrypt("hello", KEY_A);

        assertThat(one).isNotEqualTo(two);
        assertThat(AESUtil.decrypt(one, KEY_A)).isEqualTo("hello");
    }

    @Test
    void staticEncryptionValidatesInputs() {
        assertThatThrownBy(() -> AESUtil.encrypt(" ", KEY_A)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AESUtil.encrypt("x", " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AESUtil.encrypt("x", "not base64!!")).isInstanceOf(CryptoOperationException.class);
        assertThatThrownBy(() -> AESUtil.decrypt(" ", KEY_A)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AESUtil.decrypt("abc", " ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void staticDecryptionRejectsBadPayloadsAndWrongKeys() {
        String valid = AESUtil.encrypt("hello", KEY_A);

        assertThatThrownBy(() -> AESUtil.decrypt("!!!not-base64", KEY_A)).isInstanceOf(CryptoOperationException.class);
        assertThatThrownBy(() -> AESUtil.decrypt(Base64.getEncoder().encodeToString(new byte[5]), KEY_A))
                .isInstanceOf(CryptoOperationException.class);
        assertThatThrownBy(() -> AESUtil.decrypt(valid, KEY_B)).isInstanceOf(CryptoOperationException.class);
        assertThatThrownBy(() -> AESUtil.decrypt(valid, Base64.getEncoder().encodeToString(new byte[3])))
                .isInstanceOf(CryptoOperationException.class);
    }

    @Test
    void tokenHelpersDegradeToNullOnFailure() {
        String token = util.encryTokenPanNo("4111");

        assertThat(token).isNotNull();
        assertThat(util.decryTokenPanNo(token)).isEqualTo("4111");
        assertThat(util.encryTokenPanNo(null)).isNull();
        assertThat(util.decryTokenPanNo(null)).isNull();
        assertThat(util.decryTokenPanNo("garbage")).isNull();
        util.AesKey = "";
        assertThat(util.encryTokenPanNo("1")).isNull();
    }

    @Test
    void passwordDerivedEncryptionHandlesStringsAndObjects() throws Exception {
        String text = util.encrypt((Object) "payload", "pw");
        assertThat(util.decryptData(text, "pw")).isEqualTo("payload");

        String json = util.encrypt(Map.of("a", 1), "pw");
        assertThat(util.decryptData(json, "pw")).isEqualTo("{\"a\":1}");
        assertThatThrownBy(() -> util.decryptData(text, "other")).isInstanceOf(Exception.class);
    }

    @Test
    void legacyKeyEncryptionRoundTripsAndFailsSafely() {
        String enc = util.encryptdata("value");

        assertThat(util.decryptdata(enc)).isEqualTo("value");
        assertThatThrownBy(() -> util.encryptdata(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> util.decryptdata(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> util.decryptdata("%%%")).isInstanceOf(CryptoOperationException.class);
        assertThatThrownBy(() -> util.decryptdata(AESUtil.encrypt("x", KEY_B)))
                .isInstanceOf(CryptoOperationException.class);
        assertThatThrownBy(() -> util.decryptdata(Base64.getEncoder().encodeToString(new byte[2])))
                .isInstanceOf(CryptoOperationException.class);
        ReflectionTestUtils.setField(util, "legacyAesKeyBase64", "%%");
        assertThatThrownBy(() -> util.encryptdata("x")).isInstanceOf(CryptoOperationException.class);
    }

    @Test
    void fieldMapsAreEncryptedAndDecryptedValueByValue() {
        Map<String, String> plain = Map.of("user", "bob", "pass", "pw");

        Map<String, String> encrypted = util.encryptFields(plain);

        assertThat(encrypted).containsOnlyKeys("user", "pass");
        assertThat(encrypted.get("user")).isNotEqualTo("bob");
        assertThat(util.decryptFields(encrypted)).isEqualTo(plain);
    }

    @Test
    void requestScopedKeysEncryptDecryptAndPreserveEmptyValues() {
        String enc = util.encryptdataReq("secret-value", KEY_B);

        assertThat(util.decryptdataReq(enc, KEY_B)).isEqualTo("secret-value");
        assertThat(util.encryptdataReq(null, KEY_B)).isNull();
        assertThatThrownBy(() -> util.encryptdataReq("x", "%%")).isInstanceOf(CryptoOperationException.class);
        assertThatThrownBy(() -> util.decryptdataReq(enc, KEY_A)).isInstanceOf(CryptoOperationException.class);
        assertThatThrownBy(() -> util.decryptdataReq("%%%", KEY_B)).isInstanceOf(CryptoOperationException.class);
        assertThatThrownBy(() -> util.decryptdataReq(Base64.getEncoder().encodeToString(new byte[1]), KEY_B))
                .isInstanceOf(CryptoOperationException.class);

        Map<String, String> fields = new HashMap<>();
        fields.put("a", enc);
        fields.put("b", "");
        fields.put("c", null);
        Map<String, String> out = util.decryptFieldsReq(fields, KEY_B);
        assertThat(out.get("a")).isEqualTo("secret-value");
        assertThat(out.get("b")).isEmpty();
        assertThat(out).containsEntry("c", null);
    }
}
