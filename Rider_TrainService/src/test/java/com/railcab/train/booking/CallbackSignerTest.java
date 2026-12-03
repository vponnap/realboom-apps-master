package com.railcab.train.booking;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CallbackSignerTest {

    private final CallbackSigner signer = new CallbackSigner("a-long-test-secret-value-0123456789");

    @Test
    void signatureIsDeterministicBase64UrlWithoutPadding() {
        String sig = signer.signWebview("TXN-12345678", "nonce1");
        assertThat(sig).isEqualTo(signer.signWebview("TXN-12345678", "nonce1"));
        assertThat(sig).matches("^[A-Za-z0-9_-]+$");
        assertThat(sig).hasSize(43); // 32 bytes -> 43 base64url chars, no padding
    }

    @Test
    void webviewAndReturnSignaturesDiffer() {
        assertThat(signer.signWebview("TXN-12345678", "n")).isNotEqualTo(signer.signReturn("TXN-12345678", "n"));
    }

    @Test
    void verifyAcceptsOwnSignatureForTheRightPurposeOnly() {
        String web = signer.signWebview("TXN-12345678", "n");
        String ret = signer.signReturn("TXN-12345678", "n");
        assertThat(signer.verifyWebview("TXN-12345678", "n", web)).isTrue();
        assertThat(signer.verifyReturn("TXN-12345678", "n", ret)).isTrue();
        assertThat(signer.verifyReturn("TXN-12345678", "n", web)).isFalse();
        assertThat(signer.verifyWebview("TXN-12345678", "n", ret)).isFalse();
    }

    @Test
    void verifyRejectsOtherBookingNonceOrTamperedSignature() {
        String web = signer.signWebview("TXN-12345678", "n");
        assertThat(signer.verifyWebview("TXN-87654321", "n", web)).isFalse();
        assertThat(signer.verifyWebview("TXN-12345678", "other", web)).isFalse();
        char last = web.charAt(web.length() - 1);
        String tampered = web.substring(0, web.length() - 1) + (last == 'A' ? 'B' : 'A');
        assertThat(signer.verifyWebview("TXN-12345678", "n", tampered)).isFalse();
        assertThat(signer.verifyWebview("TXN-12345678", "n", null)).isFalse();
        assertThat(signer.verifyWebview("TXN-12345678", "n", "")).isFalse();
    }

    @Test
    void differentSecretsGiveDifferentSignatures() {
        CallbackSigner other = new CallbackSigner("another-secret-value-9876543210-xyz");
        assertThat(other.signWebview("TXN-12345678", "n")).isNotEqualTo(signer.signWebview("TXN-12345678", "n"));
        assertThat(other.verifyWebview("TXN-12345678", "n", signer.signWebview("TXN-12345678", "n"))).isFalse();
    }

    @Test
    void blankSecretIsRejected() {
        assertThatThrownBy(() -> new CallbackSigner(" ")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new CallbackSigner((String) null)).isInstanceOf(IllegalStateException.class);
    }
}
