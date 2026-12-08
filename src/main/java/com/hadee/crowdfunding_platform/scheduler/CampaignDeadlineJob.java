package com.hadee.crowdfunding_platform.scheduler;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.hadee.crowdfunding_platform.service.CampaignDeadlineService;
import com.hadee.crowdfunding_platform.service.CampaignRefundApprovalService;
import com.hadee.crowdfunding_platform.service.PayoutAdminService;
import com.hadee.crowdfunding_platform.service.PayoutCreationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class CampaignDeadlineJob {

    private final CampaignDeadlineService deadlineService;
    private final PayoutCreationService payoutCreationService;
    private final PayoutAdminService payoutAdminService;
    private final CampaignRefundApprovalService refundApprovalService;

    // fixedDelay: the next run starts AFTER the previous one finished, so runs never overlap.
    @Scheduled(fixedDelayString = "${givelives.deadline-job-interval-ms}", initialDelay = 30_000)
    public void run() {
        // 1. Close campaigns whose deadline has passed
        try {
            deadlineService.closeExpiredCampaigns();
        } catch (RuntimeException e) {
            log.error("Deadline job failed", e);
        }
        // 2. Create the payout of every successful campaign that has none yet
        try {
            payoutCreationService.createMissingPayouts();
        } catch (RuntimeException e) {
            log.error("Payout creation failed", e);
        }
        // 3. Pay the small payouts that need no review
        try {
            payoutAdminService.releasePendingPayouts();
        } catch (RuntimeException e) {
            log.error("Automatic payout release failed", e);
        }
        // 4. Mark suspended campaigns REFUNDED once all their approved refunds are done
        try {
            refundApprovalService.finishApprovedCampaigns();
        } catch (RuntimeException e) {
            log.error("Finishing refunded campaigns failed", e);
        }
    }
}