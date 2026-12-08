package com.hadee.crowdfunding_platform.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hadee.crowdfunding_platform.entity.Donation;
import com.hadee.crowdfunding_platform.entity.PaymentTransaction;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.repository.DonationRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefundStateService {

    // Everything the gateway call needs, collected while the database was open
    public record RefundRequest(Long transactionId,
                                Long donationId,
                                String paymentId,
                                BigDecimal amount,
                                String receipt) {
    }

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final DonationRepository donationRepository;

    // STEP A. Checks that this payment may be refunded and makes sure the debt
    // is written down as REFUND_INITIATED. Returns null if it must not be refunded.
    @Transactional
    public RefundRequest prepare(Long transactionId) {
        PaymentTransaction tx = paymentTransactionRepository
                .findWithDonationById(transactionId).orElse(null);
        if (tx == null || tx.getRazorpayPaymentId() == null) {
            return null;
        }

        Donation donation = tx.getDonation();
        PaymentStatus status = tx.getStatus();
        BigDecimal amount;

        if (status == PaymentStatus.REFUND_INITIATED) {
            // Late or overflow payment: the amount owed was already saved
            amount = tx.getRefundAmount();
        } else if (status == PaymentStatus.SUCCESS) {
            // A counted donation is refunded only when its campaign failed or was suspended
            CampaignStatus campaignStatus = donation.getCampaign().getStatus();
            if (campaignStatus != CampaignStatus.FAILED
                    && campaignStatus != CampaignStatus.SUSPENDED) {
                log.warn("Refund refused for transaction {}: campaign status is {}",
                        transactionId, campaignStatus);
                return null;
            }
            // Decision: the donor gets the net amount back, the 10% service fee stays with us
            amount = tx.getNetAmount();
        } else {
            return null; // CREATED, FAILED or already REFUNDED
        }

        if (amount == null || amount.signum() <= 0 || amount.compareTo(tx.getAmount()) > 0) {
            log.error("Invalid refund amount {} for transaction {}", amount, transactionId);
            return null;
        }

        if (status == PaymentStatus.SUCCESS) {
            // Write the intent down. If somebody else got there first, this changes 0 rows.
            int claimed = paymentTransactionRepository.changeStatusWithRefundAmount(
                    transactionId, PaymentStatus.SUCCESS, PaymentStatus.REFUND_INITIATED, amount);
            if (claimed == 0) {
                return null;
            }
        }

        return new RefundRequest(transactionId, donation.getId(),
                tx.getRazorpayPaymentId(), amount, "refund_tx_" + transactionId);
    }

    // STEP C. The gateway has sent the money. Save that, and mark a counted donation REFUNDED,
    // both in ONE transaction. Returns false if the payment was no longer waiting for a refund.
    @Transactional
    public boolean complete(RefundRequest request, String refundId) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);

        int updated = paymentTransactionRepository.changeStatusWithRefundResult(
                request.transactionId(), PaymentStatus.REFUND_INITIATED, PaymentStatus.REFUNDED,
                refundId, now);
        if (updated == 0) {
            return false;
        }

        // A counted donation (COMPLETED) becomes REFUNDED. A late or overflow donation
        // is FAILED and stays FAILED: it was never counted, so there is nothing to undo.
        donationRepository.changeStatusIfCurrent(
                request.donationId(), DonationStatus.COMPLETED, DonationStatus.REFUNDED);
        return true;
    }

    // The gateway refused or failed. The payment stays REFUND_INITIATED so it can be retried.
    @Transactional
    public void recordFailure(Long transactionId, String message) {
        String reason = "Refund attempt failed: " + (message == null ? "unknown error" : message);
        if (reason.length() > 500) {
            reason = reason.substring(0, 500);
        }
                paymentTransactionRepository.recordRefundFailure(
                transactionId, PaymentStatus.REFUND_INITIATED, reason);
    }
}