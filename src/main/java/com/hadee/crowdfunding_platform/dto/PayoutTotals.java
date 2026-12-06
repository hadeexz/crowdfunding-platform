package com.hadee.crowdfunding_platform.dto;

import java.math.BigDecimal;

// Totals of a campaign's counted payments: everything paid, our fees, and the creator's share
public record PayoutTotals(BigDecimal gross, BigDecimal fee, BigDecimal net) {
}