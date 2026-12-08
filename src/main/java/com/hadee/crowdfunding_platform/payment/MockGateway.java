package com.hadee.crowdfunding_platform.payment;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.hadee.crowdfunding_platform.service.RazorpaySignatureVerifier;
import com.hadee.crowdfunding_platform.exception.PaymentGatewayException;

import lombok.extern.slf4j.Slf4j;

@Component
@ConditionalOnProperty(name = "givelives.payment.provider", havingValue = "mock")
@Slf4j
public class MockGateway implements PaymentGateway {

    public static final String ORDER_PREFIX = "order_mock_";

        private final RazorpaySignatureVerifier signatureVerifier;
    private final String mockSecret;
    // Test switch: when true, every refund fails on purpose
    private final boolean refundFails;

    public MockGateway(RazorpaySignatureVerifier signatureVerifier,
                       @Value("${givelives.payment.mock-secret}") String mockSecret,
                       @Value("${givelives.payment.mock-refund-fail:false}") boolean refundFails) {
        this.signatureVerifier = signatureVerifier;
        this.mockSecret = mockSecret;
        this.refundFails = refundFails;
        log.warn("MOCK payment gateway is ACTIVE. Development only: no real money moves.");
        if (refundFails) {
            log.warn("MOCK refund failure switch is ON: every refund will fail on purpose.");
        }
    }

    @Override
    public String provider() {
        return "MOCK";
    }

    @Override
    public String publicKey() {
        return "mock-public-key";
    }

    @Override
    public String createOrder(Long donationId, Long campaignId, BigDecimal amount) {
        return ORDER_PREFIX + randomPart();
    }

        @Override
    public String refund(String paymentId, BigDecimal amount, String receipt) {
        // Like the order check in the mock bank: the mock only refunds its own fake payments
        if (paymentId == null || !paymentId.startsWith("pay_mock_")) {
            throw new PaymentGatewayException("Not a mock payment: " + paymentId);
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Refund amount must be more than zero");
        }
        if (refundFails) {
            throw new PaymentGatewayException("Mock gateway: refund failed (simulated)");
        }
        // Fits the database column razorpay_refund_id (max 50 characters)
        return "rfnd_mock_" + randomPart();
    }

    @Override
    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) {
        return signatureVerifier.verifyPayment(orderId, paymentId, signature, mockSecret);
    }

    /** Mock only: the signature the fake "bank" gives after a successful payment. */
    public String sign(String orderId, String paymentId) {
        return signatureVerifier.hmacSha256Hex(orderId + "|" + paymentId, mockSecret);
    }

    /** Mock only: a fake payment id. */
    public String newPaymentId() {
        return "pay_mock_" + randomPart();
    }

        @Override
    public boolean verifyWebhookSignature(String rawBody, String signature) {
        return signatureVerifier.matches(rawBody, mockSecret, signature);
    }

    /** Mock only: signs a webhook body the way the real gateway would. */
    public String signWebhook(String rawBody) {
        return signatureVerifier.hmacSha256Hex(rawBody, mockSecret);
    }

    /** Mock only: a fake webhook event id. */
    public String newEventId() {
        return "evt_mock_" + randomPart();
    }

    private String randomPart() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }
}