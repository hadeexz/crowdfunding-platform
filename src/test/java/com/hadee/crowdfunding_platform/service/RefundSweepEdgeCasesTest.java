package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;

@ExtendWith(MockitoExtension.class)
class RefundSweepEdgeCasesTest {

    @Mock
    private PaymentTransactionRepository paymentRepo;
    @Mock
    private CampaignRepository campaignRepo;
    @Mock
    private RefundService refundService;
    @Mock
    private CampaignRefundCloser campaignRefundCloser;
    @Mock
    private GiveLivesProperties props;

    @InjectMocks
    private RefundSweepService service;

    @BeforeEach
    void setUp() {
        when(props.getRefundMaxAttempts()).thenReturn(5);
        when(props.getJobBatchSize()).thenReturn(50);
    }

    private void readyCampaigns(Long... ids) {
        when(campaignRepo.findReadyToMarkRefunded(eq(CampaignStatus.FAILED), eq(DonationStatus.REFUNDED),
                anyCollection(), any(Pageable.class))).thenReturn(List.of(ids));
    }

    @Test
    void skipped_payments_are_counted_as_skipped_not_as_refunded_or_failed() {
        when(paymentRepo.findIdsToRefund(eq(PaymentStatus.REFUND_INITIATED), anyInt(), any(Pageable.class)))
                .thenReturn(List.of(1L, 2L));
        when(refundService.refundPayment(1L)).thenReturn(RefundService.Outcome.NOT_REFUNDABLE);
        when(refundService.refundPayment(2L)).thenReturn(RefundService.Outcome.ALREADY_IN_PROGRESS);

        RefundSweepService.SweepResult result = service.run();

        assertEquals(0, result.refunded());
        assertEquals(0, result.failed());
        assertEquals(2, result.notRefundable());
    }

    @Test
    void a_conflict_while_finishing_one_campaign_does_not_stop_the_others() {
        readyCampaigns(10L, 11L);
        when(campaignRefundCloser.markRefundedIfDone(10L))
                .thenThrow(new OptimisticLockingFailureException("changed"));
        when(campaignRefundCloser.markRefundedIfDone(11L)).thenReturn(true);

        assertEquals(1, service.run().campaignsFinished());
    }

    @Test
    void an_unexpected_error_while_finishing_one_campaign_does_not_stop_the_others() {
        readyCampaigns(10L, 11L);
        when(campaignRefundCloser.markRefundedIfDone(10L)).thenThrow(new IllegalStateException("boom"));
        when(campaignRefundCloser.markRefundedIfDone(11L)).thenReturn(true);

        assertEquals(1, service.run().campaignsFinished());
    }

    @Test
    void stuck_refunds_are_only_reported_and_never_break_the_run() {
        when(paymentRepo.countByStatusAndRefundAttemptsGreaterThanEqual(PaymentStatus.REFUND_INITIATED, 5))
                .thenReturn(3L);

        assertDoesNotThrow(() -> service.run());
    }

    @Test
    void each_run_is_limited_to_the_configured_batch_size_and_retry_limit() {
        service.run();

        verify(paymentRepo).findIdsToRefund(PaymentStatus.REFUND_INITIATED, 5, PageRequest.of(0, 50));
        verify(paymentRepo).findIdsToRefundByCampaignStatus(
                PaymentStatus.SUCCESS, CampaignStatus.FAILED, 5, PageRequest.of(0, 50));
    }
}