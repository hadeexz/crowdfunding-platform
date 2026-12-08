package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;

@ExtendWith(MockitoExtension.class)
class RefundSweepServiceTest {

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

    private void owed(Long... ids) {
        when(paymentRepo.findIdsToRefund(eq(PaymentStatus.REFUND_INITIATED), anyInt(), any(Pageable.class)))
                .thenReturn(List.of(ids));
    }

    private void countedInFailedCampaigns(Long... ids) {
        when(paymentRepo.findIdsToRefundByCampaignStatus(eq(PaymentStatus.SUCCESS),
                eq(CampaignStatus.FAILED), anyInt(), any(Pageable.class))).thenReturn(List.of(ids));
    }

    @Test
    void refunds_owed_payments_and_counted_payments_of_failed_campaigns() {
        owed(1L, 2L);
        countedInFailedCampaigns(3L);
        when(refundService.refundPayment(1L)).thenReturn(RefundService.Outcome.REFUNDED);
        when(refundService.refundPayment(2L)).thenReturn(RefundService.Outcome.GATEWAY_FAILED);
        when(refundService.refundPayment(3L)).thenReturn(RefundService.Outcome.REFUNDED);

        RefundSweepService.SweepResult result = service.run();

        assertEquals(2, result.refunded());
        assertEquals(1, result.failed());
    }

    @Test
    void one_unexpected_error_does_not_stop_the_other_refunds() {
        owed(1L, 2L);
        when(refundService.refundPayment(1L)).thenThrow(new IllegalStateException("boom"));
        when(refundService.refundPayment(2L)).thenReturn(RefundService.Outcome.REFUNDED);

        RefundSweepService.SweepResult result = service.run();

        assertEquals(1, result.refunded());
        assertEquals(1, result.failed());
    }

    @Test
    void finishes_the_campaigns_that_are_fully_refunded() {
        when(campaignRepo.findReadyToMarkRefunded(eq(CampaignStatus.FAILED), eq(DonationStatus.REFUNDED),
                anyCollection(), any(Pageable.class))).thenReturn(List.of(10L, 11L));
        when(campaignRefundCloser.markRefundedIfDone(10L)).thenReturn(true);
        when(campaignRefundCloser.markRefundedIfDone(11L)).thenReturn(false);

        assertEquals(1, service.run().campaignsFinished());
    }

    @Test
    void nothing_to_do_means_nothing_happens() {
        RefundSweepService.SweepResult result = service.run();

        assertEquals(0, result.refunded());
        assertEquals(0, result.failed());
        assertEquals(0, result.campaignsFinished());
        verifyNoInteractions(refundService, campaignRefundCloser);
    }
}