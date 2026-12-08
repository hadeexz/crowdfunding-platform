package com.hadee.crowdfunding_platform.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.hadee.crowdfunding_platform.entity.enums.PayoutStatus;

public record PayoutResponse(
        Long id,
        Long campaignId,
        String campaignTitle,
        Long creatorId,
        String creatorName,
        BigDecimal grossAmount,
        BigDecimal platformFee,
        BigDecimal payoutAmount,
        boolean requiresReview,
        PayoutStatus status,
        String remarks,
        LocalDateTime reviewedAt,
        String payoutReference,
        LocalDateTime releasedAt,
        LocalDateTime createdAt
) {}