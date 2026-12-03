package com.rider.admin.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.shared.config.RazorpayProperties;
import com.rider.admin.webhook.controller.WebhookController;
import com.rider.admin.webhook.service.WebhookService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WebhookControllerTest {
    private static final String SECRET = "whsec-test-secret";
    private static final String BODY = "{\"event\":\"payment.captured\",\"payload\":{}}";

    private WebhookService service;
    private MockMvc mvc;

    private void setUp(String webhookSecret) {
        RazorpayProperties properties = new RazorpayProperties();
        properties.setWebhookSecret(webhookSecret);
        service = spy(new WebhookService(properties));
        mvc = MockMvcBuilders.standaloneSetup(new WebhookController(service, new ObjectMapper())).build();
    }

    private static String sign(String secret, String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void noSecretConfiguredRejectsEveryCallWith503AndProcessesNothing() throws Exception {
        for (String secret : new String[] {null, "", "  "}) {
            setUp(secret);
            mvc.perform(post("/api/v1/admin/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON).content(BODY)
                            .header("X-Razorpay-Signature", sign("anything", BODY)))
                    .andExpect(status().isServiceUnavailable());
            verify(service, never()).processEvent(any());
        }
    }

    @Test
    void noSecretAndNoSignatureIsStillRejected() throws Exception {
        setUp("");
        mvc.perform(post("/api/v1/admin/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isServiceUnavailable());
        verify(service, never()).processEvent(any());
    }

    @Test
    void missingSignatureHeaderIs401() throws Exception {
        setUp(SECRET);
        mvc.perform(post("/api/v1/admin/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/admin/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON).content(BODY)
                .header("X-Razorpay-Signature", " ")).andExpect(status().isUnauthorized());
        verify(service, never()).processEvent(any());
    }

    @Test
    void wrongSignatureAndTamperedBodyAre401() throws Exception {
        setUp(SECRET);
        mvc.perform(post("/api/v1/admin/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON).content(BODY)
                .header("X-Razorpay-Signature", sign("other-secret", BODY))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/admin/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON).content(BODY + " ")
                .header("X-Razorpay-Signature", sign(SECRET, BODY))).andExpect(status().isUnauthorized());
        verify(service, never()).processEvent(any());
    }

    @Test
    void validSignatureOverTheRawBodyIsAccepted() throws Exception {
        setUp(SECRET);
        mvc.perform(post("/api/v1/admin/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON).content(BODY)
                .header("X-Razorpay-Signature", sign(SECRET, BODY))).andExpect(status().isOk());
        verify(service).processEvent(any());
    }

    @Test
    void nonAsciiBodyIsVerifiedByteExactly() throws Exception {
        setUp(SECRET);
        String body = "{\"event\":\"order.paid\",\"note\":\"café ₹100\"}";
        mvc.perform(post("/api/v1/admin/webhooks/razorpay").contentType(MediaType.APPLICATION_JSON)
                        .content(body.getBytes(StandardCharsets.UTF_8))
                        .header("X-Razorpay-Signature", sign(SECRET, body)))
                .andExpect(status().isOk());
    }

    @Test
    void legacyBooleanVerifyIsFailClosedToo() throws Exception {
        setUp("");
        assertThat(service.verifySignature(BODY, sign("x", BODY))).isFalse();
        setUp(SECRET);
        assertThat(service.verifySignature(BODY, sign(SECRET, BODY))).isTrue();
        assertThat(service.verifySignature(BODY, null)).isFalse();
    }
}
