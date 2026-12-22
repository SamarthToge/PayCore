package com.SamarthToge.PayCore.service;

import com.SamarthToge.PayCore.exception.InvalidSignatureException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Verifies Razorpay test-mode payment signatures using constant-time HMAC-SHA256 comparison.
 */
@Component
public class RazorpaySignatureVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final String keyId;
    private final String keySecret;
    private final boolean testMode;

    public RazorpaySignatureVerifier(
            @Value("${razorpay.key-id:}") String keyId,
            @Value("${razorpay.key-secret:}") String keySecret,
            @Value("${razorpay.test-mode:true}") boolean testMode
    ) {
        this.keyId = keyId == null ? "" : keyId.trim();
        this.keySecret = keySecret == null ? "" : keySecret.trim();
        this.testMode = testMode;
    }

    public String getKeyId() {
        return keyId;
    }

    public boolean isTestMode() {
        return testMode;
    }

    public void verifySignature(String orderId, String paymentId, String providedSignature) {
        if (keySecret.isBlank()) {
            throw new IllegalStateException("Razorpay key secret is not configured");
        }
        if (orderId == null || paymentId == null || providedSignature == null || providedSignature.isBlank()) {
            throw new InvalidSignatureException("Payment verification fields must not be blank");
        }

        String expectedHex = computeHmacHex(orderId + "|" + paymentId, keySecret);
        String normalizedProvided = providedSignature.trim().toLowerCase(Locale.ROOT);

        boolean matches = MessageDigest.isEqual(
                expectedHex.getBytes(StandardCharsets.UTF_8),
                normalizedProvided.getBytes(StandardCharsets.UTF_8)
        );
        if (!matches) {
            throw new InvalidSignatureException("Razorpay payment signature verification failed");
        }
    }

    private String computeHmacHex(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }
}
