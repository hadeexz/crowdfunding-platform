package com.hadee.crowdfunding_platform.payment;

import java.math.BigDecimal;

// Sends money to a creator. Only a mock exists for now; a real bank/UPI version comes later.
public interface PayoutGateway {

    // Returns the transfer reference. Calling it again for the same payout gives the same reference.
    String send(Long payoutId, BigDecimal amount);
}