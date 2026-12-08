package com.hadee.crowdfunding_platform.service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.hadee.crowdfunding_platform.payment.PaymentGateway;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefundService {

    public enum Outcome {
        REFUNDED,             // money sent back and saved
        NOT_REFUNDABLE,       // not found, wrong state, or the campaign's money is not refundable
        ALREADY_IN_PROGRESS,  // another refund of the same payment is running right now
        GATEWAY_FAILED        // the gateway failed; the refund stays owed and can be retried
    }

    private final RefundStateService stateService;
    private final PaymentGateway paymentGateway;

    // Payments being refunded right now (this server). Stops two overlapping calls from
    // sending the same refund twice.
    private final Set<Long> inProgress = ConcurrentHashMap.newKeySet();

    // NOT @Transactional on purpose: no database transaction is held open during the gateway call.
    public Outcome refundPayment(Long transactionId) {
        if (!inProgress.add(transactionId)) {
            return Outcome.ALREADY_IN_PROGRESS;
        }
        try {
            // A: check the rules and write the intent
            RefundStateService.RefundRequest request = stateService.prepare(transactionId);
            if (request == null) {
                return Outcome.NOT_REFUNDABLE;
            }

            // B: ask the gateway to send the money back
            String refundId;
            try {
                refundId = paymentGateway.refund(
                        request.paymentId(), request.amount(), request.receipt());
            } catch (RuntimeException e) {
                log.warn("Gateway refund failed for transaction {}: {}", transactionId, e.getMessage());
                stateService.recordFailure(transactionId, e.getMessage());
                return Outcome.GATEWAY_FAILED;
            }

            // C: save the result
            try {
                boolean saved = stateService.complete(request, refundId);
                if (!saved) {
                    log.error("Refund {} was sent for transaction {} but the payment was no longer "
                            + "waiting for a refund. Check it by hand.", refundId, transactionId);
                    return Outcome.NOT_REFUNDABLE;
                }
            } catch (RuntimeException e) {
                log.error("MONEY WAS REFUNDED (refund id {}) for transaction {} but saving it failed. "
                        + "Fix the row by hand and do NOT refund it again.", refundId, transactionId, e);
                throw e;
            }

            log.info("Refunded transaction {}: {} (refund id {})",
                    transactionId, request.amount(), refundId);
            return Outcome.REFUNDED;
        } finally {
            inProgress.remove(transactionId);
        }
    }
}