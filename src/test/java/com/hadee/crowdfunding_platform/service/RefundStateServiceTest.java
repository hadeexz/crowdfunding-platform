package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.contains;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.Donation;
import com.hadee.crowdfunding_platform.entity.PaymentTransaction;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.repository.DonationRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;

@ExtendWith(MockitoExtension.class)
class RefundStateServiceTest {

    @Mock
    private PaymentTransactionRepository paymentRepo;
    @Mock
    private DonationRepository donationRepo;

    @InjectMocks
    private RefundStateService service;

    private final BigDecimal net = new BigDecimal("90.00");

    // A 100 payment: fee 10, net 90
    private PaymentTransaction tx(PaymentStatus status, CampaignStatus campaignStatus) {
        Campaign campaign = new Campaign();
        campaign.setStatus(campaignStatus);

        Donation donation = new Donation();
        donation.setId(10L);
        donation.setCampaign(campaign);
        donation.setStatus(DonationStatus.COMPLETED);

        PaymentTransaction tx = new PaymentTransaction();
        tx.setId(1L);
        tx.setDonation(donation);
        tx.setStatus(status);
        tx.setRazorpayPaymentId("pay_mock_1");
        tx.setAmount(new BigDecimal("100.00"));
        tx.setPlatformFee(new BigDecimal("10.00"));
        tx.setNetAmount(net);

        when(paymentRepo.findWithDonationById(1L)).thenReturn(Optional.of(tx));
        return tx;
    }

    @Test
    void refund_due_payment_is_prepared_with_its_stored_refund_amount() {
        PaymentTransaction tx = tx(PaymentStatus.REFUND_INITIATED, CampaignStatus.ACTIVE);
        tx.setRefundAmount(net);

        RefundStateService.RefundRequest r = service.prepare(1L);

        assertNotNull(r);
        assertEquals(0, net.compareTo(r.amount()));
        assertEquals("pay_mock_1", r.paymentId());
        assertEquals("refund_tx_1", r.receipt());
        // already REFUND_INITIATED: nothing to claim
        verify(paymentRepo, never()).changeStatusWithRefundAmount(any(), any(), any(), any());
    }

    @Test
    void successful_payment_of_a_failed_campaign_is_claimed_with_the_net_amount() {
        tx(PaymentStatus.SUCCESS, CampaignStatus.FAILED);
        when(paymentRepo.changeStatusWithRefundAmount(1L, PaymentStatus.SUCCESS,
                PaymentStatus.REFUND_INITIATED, net)).thenReturn(1);

        RefundStateService.RefundRequest r = service.prepare(1L);

        assertNotNull(r);
        assertEquals(0, net.compareTo(r.amount()));
        assertEquals(10L, r.donationId());
    }

    @Test
    void successful_payment_of_a_successful_campaign_is_never_refunded() {
        tx(PaymentStatus.SUCCESS, CampaignStatus.SUCCESSFUL);

        assertNull(service.prepare(1L));
        verify(paymentRepo, never()).changeStatusWithRefundAmount(any(), any(), any(), any());
    }

    @Test
    void payment_that_someone_else_already_claimed_is_skipped() {
        tx(PaymentStatus.SUCCESS, CampaignStatus.FAILED);
        when(paymentRepo.changeStatusWithRefundAmount(1L, PaymentStatus.SUCCESS,
                PaymentStatus.REFUND_INITIATED, net)).thenReturn(0);

        assertNull(service.prepare(1L));
    }

    @Test
    void already_refunded_payment_is_skipped() {
        tx(PaymentStatus.REFUNDED, CampaignStatus.FAILED);

        assertNull(service.prepare(1L));
    }

    @Test
    void payment_that_was_never_paid_is_skipped() {
        tx(PaymentStatus.CREATED, CampaignStatus.FAILED);

        assertNull(service.prepare(1L));
    }

    @Test
    void complete_marks_the_payment_refunded_and_a_counted_donation_refunded() {
        RefundStateService.RefundRequest request =
                new RefundStateService.RefundRequest(1L, 10L, "pay_mock_1", net, "refund_tx_1");
        when(paymentRepo.changeStatusWithRefundResult(eq(1L), eq(PaymentStatus.REFUND_INITIATED),
                eq(PaymentStatus.REFUNDED), eq("rfnd_mock_1"), any(LocalDateTime.class))).thenReturn(1);

        assertTrue(service.complete(request, "rfnd_mock_1"));
        verify(donationRepo).changeStatusIfCurrent(10L, DonationStatus.COMPLETED, DonationStatus.REFUNDED);
    }

    @Test
    void complete_does_nothing_more_when_the_payment_was_not_waiting_for_a_refund() {
        RefundStateService.RefundRequest request =
                new RefundStateService.RefundRequest(1L, 10L, "pay_mock_1", net, "refund_tx_1");
        when(paymentRepo.changeStatusWithRefundResult(eq(1L), eq(PaymentStatus.REFUND_INITIATED),
                eq(PaymentStatus.REFUNDED), eq("rfnd_mock_1"), any(LocalDateTime.class))).thenReturn(0);

        assertFalse(service.complete(request, "rfnd_mock_1"));
        verifyNoInteractions(donationRepo);
    }


    @Test
    void recording_a_failure_saves_the_reason_and_counts_the_attempt() {
        service.recordFailure(1L, "gateway down");

        verify(paymentRepo).recordRefundFailure(eq(1L), eq(PaymentStatus.REFUND_INITIATED),
                contains("gateway down"));
    }
}