package com.matrimonial.api.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentSignatureUtilTest {

    @Test
    void sha512HexMatchesKnownTestVector() {
        assertThat(PaymentSignatureUtil.sha512Hex("hello")).isEqualTo(
                "9b71d224bd62f3785d96d46ad3ea3d73319bfbc2890caadae2dff72519673ca72323c3d99ba5c11d7c7acc6e14b8c5da0c4663475c2e5c3adef46f73bcdec043");
    }

    @Test
    void sha512HexOfEmptyStringMatchesKnownTestVector() {
        assertThat(PaymentSignatureUtil.sha512Hex("")).isEqualTo(
                "cf83e1357eefb8bdf1542850d66d8007d620e4050b5715dc83f4a921d36ce9ce47d0d13c5d85f2b0ff8318d2877eec2f63b931bd47417a81a538327af927da3e");
    }

    @Test
    void hmacSha256HexMatchesKnownTestVector() {
        assertThat(PaymentSignatureUtil.hmacSha256Hex("The quick brown fox jumps over the lazy dog", "key")).isEqualTo(
                "f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8");
    }

    @Test
    void hmacSha256HexIsDifferentForDifferentSecrets() {
        String hashWithFirstSecret = PaymentSignatureUtil.hmacSha256Hex("payload", "secret-one");
        String hashWithSecondSecret = PaymentSignatureUtil.hmacSha256Hex("payload", "secret-two");

        assertThat(hashWithFirstSecret).isNotEqualTo(hashWithSecondSecret);
    }
}
