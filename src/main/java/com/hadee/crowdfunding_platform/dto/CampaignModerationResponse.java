package com.hadee.crowdfunding_platform.dto;

import java.time.LocalDateTime;

import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;

public record CampaignModerationResponse(
        Long campaignId,
        String title,
        CampaignStatus status,
        String suspensionReason,
        LocalDateTime suspendedAt
) {}