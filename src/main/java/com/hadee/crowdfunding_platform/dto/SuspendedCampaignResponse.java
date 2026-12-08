package com.hadee.crowdfunding_platform.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SuspendedCampaignResponse(
        Long campaignId,
        String title,
        Long creatorId,
        String creatorName,
        BigDecimal currentAmount,
        String suspensionReason,
        LocalDateTime suspendedAt
) {}