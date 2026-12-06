package com.hadee.crowdfunding_platform.payment;

import java.math.BigDecimal;

import org.springframework.stereotype.Component;

import com.hadee.crowdfunding_platform.exception.PaymentGatewayException;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class MockPayoutGateway implements PayoutGateway {

    public MockPayoutGateway() {
        log.warn("MOCK payout gateway is ACTIVE. Development only: no real money moves.");
    }

    @Override
    public String send(Long payoutId, BigDecimal amount) {
        if (payoutId == null || amount == null || amount.signum() <= 0) {
            throw new PaymentGatewayException("Payout amount must be positive");
        }
        // Same payout id always gives the same reference (this imitates an idempotency key)
        return "PAYOUT_MOCK_" + payoutId;
    }
}