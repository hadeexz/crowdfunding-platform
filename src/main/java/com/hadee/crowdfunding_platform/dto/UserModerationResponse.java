package com.hadee.crowdfunding_platform.dto;

public record UserModerationResponse(
        Long userId,
        String fullName,
        boolean banned,
        String banReason,
        int campaignsSuspended,
        int campaignsSkipped
) {}