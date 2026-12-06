package com.hadee.crowdfunding_platform.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefundSweepService {

    public record SweepResult(int refunded, int failed, int notRefundable, int campaignsFinished) {
    }

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final CampaignRepository campaignRepository;
    private final RefundService refundService;
    private final CampaignRefundCloser campaignRefundCloser;
    private final GiveLivesProperties props;

    // NOT @Transactional on purpose: every refund and every campaign has its own small transaction.
    public SweepResult run() {
        int maxAttempts = props.getRefundMaxAttempts();
        Pageable batch = PageRequest.of(0, props.getJobBatchSize());

        // 1. Payments we already owe a refund for (late payments, overflow, earlier failed tries)
        List<Long> ids = new ArrayList<>(paymentTransactionRepository.findIdsToRefund(
                PaymentStatus.REFUND_INITIATED, maxAttempts, batch));

        // 2. Counted donations of campaigns that FAILED
        ids.addAll(paymentTransactionRepository.findIdsToRefundByCampaignStatus(
                PaymentStatus.SUCCESS, CampaignStatus.FAILED, maxAttempts, batch));

        int refunded = 0;
        int failed = 0;
        int notRefundable = 0;
        for (Long id : ids) {
            try {
                RefundService.Outcome outcome = refundService.refundPayment(id);
                switch (outcome) {
                    case REFUNDED -> refunded++;
                    case GATEWAY_FAILED -> failed++;
                    default -> notRefundable++;
                }
            } catch (RuntimeException e) {
                // One bad payment must not stop the others
                failed++;
                log.error("Refund sweep: transaction {} could not be processed", id, e);
            }
        }

        // 3. Failed campaigns whose refunds are all done become REFUNDED
        int finished = 0;
        List<Long> readyCampaigns = campaignRepository.findReadyToMarkRefunded(
                CampaignStatus.FAILED, DonationStatus.REFUNDED,
                CampaignRefundCloser.OPEN_PAYMENT_STATUSES, batch);
        for (Long campaignId : readyCampaigns) {
            try {
                if (campaignRefundCloser.markRefundedIfDone(campaignId)) {
                    finished++;
                    log.info("Campaign {} fully refunded", campaignId);
                }
            } catch (ConcurrencyFailureException e) {
                log.warn("Campaign {} changed while finishing, will retry on the next run", campaignId);
            } catch (RuntimeException e) {
                log.error("Could not finish campaign {}", campaignId, e);
            }
        }

        // 4. Tell a human about refunds we gave up on
        long stuck = paymentTransactionRepository.countByStatusAndRefundAttemptsGreaterThanEqual(
                PaymentStatus.REFUND_INITIATED, maxAttempts);
        if (stuck > 0) {
            log.warn("{} refund(s) are stuck after {} failed attempts. "
                    + "Retry them with POST /api/admin/refunds/{{id}}/retry", stuck, maxAttempts);
        }

        if (refunded > 0 || failed > 0 || finished > 0) {
            log.info("Refund sweep: refunded={}, failed={}, skipped={}, campaigns finished={}",
                    refunded, failed, notRefundable, finished);
        }
        return new SweepResult(refunded, failed, notRefundable, finished);
    }
}