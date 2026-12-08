package com.hadee.crowdfunding_platform.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.hadee.crowdfunding_platform.exception.PaymentGatewayException;

class MockPayoutGatewayTest {

    private final MockPayoutGateway gateway = new MockPayoutGateway();

    @Test
    void reference_is_built_from_the_payout_id_so_repeating_gives_the_same_one() {
        assertEquals("PAYOUT_MOCK_5", gateway.send(5L, new BigDecimal("900.00")));
        assertEquals("PAYOUT_MOCK_5", gateway.send(5L, new BigDecimal("900.00")));
    }

    @Test
    void zero_or_negative_amount_is_rejected() {
        assertThrows(PaymentGatewayException.class, () -> gateway.send(5L, BigDecimal.ZERO));
        assertThrows(PaymentGatewayException.class, () -> gateway.send(5L, new BigDecimal("-1")));
    }
}