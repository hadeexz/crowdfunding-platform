package com.hadee.crowdfunding_platform.payment;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.hadee.crowdfunding_platform.exception.PaymentGatewayException;

import com.hadee.crowdfunding_platform.service.RazorpaySignatureVerifier;

class MockGatewayTest {

       private final MockGateway gateway =
            new MockGateway(new RazorpaySignatureVerifier(), "test-secret", false);

    private final MockGateway failingGateway =
            new MockGateway(new RazorpaySignatureVerifier(), "test-secret", true);
    @Test
    void order_id_has_mock_prefix_and_fits_the_database_column() {
        String id = gateway.createOrder(1L, 2L, new BigDecimal("100"));
        assertTrue(id.startsWith(MockGateway.ORDER_PREFIX));
        assertTrue(id.length() <= 50);
    }

    @Test
    void signed_payment_verifies() {
        String payId = gateway.newPaymentId();
        String signature = gateway.sign("order_mock_1", payId);
        assertTrue(gateway.verifyPaymentSignature("order_mock_1", payId, signature));
    }

    @Test
    void tampered_payment_is_rejected() {
        String payId = gateway.newPaymentId();
        String signature = gateway.sign("order_mock_1", payId);
        assertFalse(gateway.verifyPaymentSignature("order_mock_1", "pay_mock_other", signature));
        assertFalse(gateway.verifyPaymentSignature("order_mock_1", payId, "abc123"));
    }

        @Test
    void refund_returns_a_mock_refund_id_that_fits_the_database_column() {
        String refundId = gateway.refund(gateway.newPaymentId(), new BigDecimal("90.00"), "refund_tx_1");
        assertTrue(refundId.startsWith("rfnd_mock_"));
        assertTrue(refundId.length() <= 50);
    }

    @Test
    void refund_of_a_payment_that_is_not_a_mock_payment_is_refused() {
        assertThrows(PaymentGatewayException.class,
                () -> gateway.refund("pay_real_123", new BigDecimal("90.00"), "refund_tx_1"));
    }

    @Test
    void refund_of_zero_or_negative_amount_is_refused() {
        String payId = gateway.newPaymentId();
        assertThrows(IllegalArgumentException.class,
                () -> gateway.refund(payId, BigDecimal.ZERO, "refund_tx_1"));
        assertThrows(IllegalArgumentException.class,
                () -> gateway.refund(payId, new BigDecimal("-5"), "refund_tx_1"));
    }

    @Test
    void refund_fails_when_the_failure_switch_is_on() {
        assertThrows(PaymentGatewayException.class,
                () -> failingGateway.refund(failingGateway.newPaymentId(), new BigDecimal("90.00"), "refund_tx_1"));
    }

}