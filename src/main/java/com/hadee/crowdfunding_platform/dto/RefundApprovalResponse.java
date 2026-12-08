package com.hadee.crowdfunding_platform.dto;

public record RefundApprovalResponse(
        Long campaignId,
        int paymentsMarkedForRefund,
        String message
) {}