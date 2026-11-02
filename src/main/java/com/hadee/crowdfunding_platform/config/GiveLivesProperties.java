package com.hadee.crowdfunding_platform.config;

import java.math.BigDecimal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.Getter;

@Component
@Getter
public class GiveLivesProperties {

    @Value("${givelives.platform-fee-percent}")
    private BigDecimal platformFeePercent;

    @Value("${givelives.min-campaign-goal}")
    private BigDecimal minCampaignGoal;

    @Value("${givelives.payout-review-threshold}")
    private BigDecimal payoutReviewThreshold;

    @Value("${givelives.campaign-min-days}")
    private int campaignMinDays;

    @Value("${givelives.campaign-max-days}")
    private int campaignMaxDays;

        @Value("${givelives.min-donation-amount}")
    private BigDecimal minDonationAmount;

    @Value("${givelives.pending-donation-expiry-minutes}")
    private int pendingDonationExpiryMinutes;

        @Value("${givelives.deadline-job-interval-ms}")
    private long deadlineJobIntervalMs;

    @Value("${givelives.refund-job-interval-ms}")
    private long refundJobIntervalMs;

    @Value("${givelives.job-batch-size}")
    private int jobBatchSize;

    @Value("${givelives.refund-max-attempts}")
    private int refundMaxAttempts;
}